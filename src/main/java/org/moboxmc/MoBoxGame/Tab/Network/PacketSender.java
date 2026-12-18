package org.moboxmc.MoBoxGame.Tab.Network;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Util.LegacyJson;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 兼容 Spigot 1.8.8 与 Paper 26.3 的 Tab 数据包发送器。
 *
 * <p>优先使用 Paper 公开页眉页脚 API 与现代 NMS 玩家信息数据包，
 * 在 1.8.8 上回退到 v1_8_R3 原生数据包；无法解析时记录服务端版本、
 * 句柄类型和缺失原因，并安全降级为忽略对应能力。</p>
 */
public final class PacketSender {
    private static final String ACTION_ADD = "ADD_PLAYER";
    private static final String ACTION_REMOVE = "REMOVE_PLAYER";

    private static final String MODERN_PACKET_CLASS = "net.minecraft.network.protocol.Packet";
    private static final String MODERN_TAB_PACKET_CLASS =
            "net.minecraft.network.protocol.game.ClientboundTabListPacket";
    private static final String MODERN_PLAYER_INFO_CLASS =
            "net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket";
    private static final String CRAFT_CHAT_MESSAGE_CLASS =
            "org.bukkit.craftbukkit.util.CraftChatMessage";
    private static final String MODERN_CONNECTION_FIELD = "connection";
    private static final String LEGACY_CONNECTION_FIELD = "playerConnection";

    private final LibLogger logger;
    private final Set<String> warningCache;
    private volatile boolean initialized;
    private HeaderTransport headerTransport;
    private PlayerInfoTransport playerInfoTransport;
    private PacketTransportPlan plan;

    public PacketSender(LibLogger logger) {
        if (logger == null) {
            throw new IllegalArgumentException("日志接口不能为空");
        }
        this.logger = logger;
        this.warningCache = Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    }

    public boolean sendHeaderFooter(Player player,String header,String footer) {
        if (player == null) {
            return false;
        }
        initialize(player);
        HeaderTransport transport = headerTransport;
        if (transport == null) {
            return false;
        }
        try {
            return transport.send(player,header == null ? "" : header,footer == null ? "" : footer);
        } catch (Exception e) {
            warnOnce("header-" + transport.path().name(),"发送 Tab 页眉页脚失败（"
                    + transport.path().getDescription() + "）：" + rootMessage(e));
            return false;
        }
    }

    public boolean removePlayerInfo(Player viewer,Collection<? extends Player> targets) {
        return sendPlayerInfo(viewer,ACTION_REMOVE,targets);
    }

    public boolean addPlayerInfo(Player viewer,Collection<? extends Player> targets) {
        return sendPlayerInfo(viewer,ACTION_ADD,targets);
    }

    private boolean sendPlayerInfo(Player viewer,String action,Collection<? extends Player> targets) {
        if (viewer == null || targets == null || targets.isEmpty()) {
            return false;
        }
        initialize(viewer);
        PlayerInfoTransport transport = playerInfoTransport;
        if (transport == null) {
            return false;
        }
        try {
            return transport.send(viewer,targets,ACTION_ADD.equals(action));
        } catch (Exception e) {
            warnOnce("player-info-" + transport.path().name(),"发送 Tab 玩家信息更新失败（"
                    + transport.path().getDescription() + "，action=" + action + "）：" + rootMessage(e));
            return false;
        }
    }

    /**
     * 返回当前探测结果，未初始化时返回等待玩家连接提示。
     */
    public String getTransportDescription() {
        PacketTransportPlan current = plan;
        return current == null ? "等待在线玩家后探测服务端数据包通道" : current.describe();
    }

    private void initialize(Player player) {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            String serverVersion = safeServerVersion();
            String playerClassName = player == null ? "null" : player.getClass().getName();
            try {
                Method handleMethod = findMethod(player.getClass(),"getHandle");
                if (handleMethod == null) {
                    throw new NoSuchMethodException(playerClassName + ".getHandle");
                }
                Class<?> handleClass = handleMethod.getReturnType();
                String packageName = packageNameOf(handleClass);
                if (packageName.isEmpty()) {
                    throw new IllegalStateException("服务端玩家句柄缺少包名：" + handleClass.getName());
                }

                PacketTransportPlan.ServerFlavor flavor = PacketTransportPlan.detectFlavor(
                        serverVersion,handleClass.getName());
                List<String> headerFailures = new ArrayList<String>();
                HeaderTransport header = resolveHeaderTransport(player,handleMethod,handleClass,headerFailures);
                List<String> playerInfoFailures = new ArrayList<String>();
                PlayerInfoTransport playerInfo = resolvePlayerInfoTransport(player,handleMethod,handleClass,
                        packageName,playerInfoFailures);

                PacketTransportPlan selected = PacketTransportPlan.select(flavor,
                        header != null && header.path() == PacketTransportPlan.HeaderPath.PAPER_API,
                        header != null && header.path() == PacketTransportPlan.HeaderPath.MODERN_NMS,
                        header != null && header.path() == PacketTransportPlan.HeaderPath.LEGACY_1_8,
                        playerInfo != null
                                && playerInfo.path() == PacketTransportPlan.PlayerInfoPath.MODERN_NMS,
                        playerInfo != null
                                && playerInfo.path() == PacketTransportPlan.PlayerInfoPath.PAPER_API,
                        playerInfo != null
                                && playerInfo.path() == PacketTransportPlan.PlayerInfoPath.LEGACY_1_8);
                this.headerTransport = header;
                this.playerInfoTransport = playerInfo;
                this.plan = selected;
                logSelection(selected,serverVersion,handleClass.getName(),
                        header == null ? join(headerFailures,"；") : "",
                        playerInfo == null ? join(playerInfoFailures,"；") : "");
            } catch (Exception | LinkageError e) {
                this.headerTransport = null;
                this.playerInfoTransport = null;
                this.plan = PacketTransportPlan.select(PacketTransportPlan.ServerFlavor.UNKNOWN,
                        false,false,false,false,false,false);
                logger.warn("MoBoxGame-Tab 数据包通道探测失败（服务端=" + serverVersion
                        + "，玩家类=" + playerClassName + "）：" + rootMessage(e));
            } finally {
                initialized = true;
            }
        }
    }

    private HeaderTransport resolveHeaderTransport(Player player,Method handleMethod,Class<?> handleClass,
                                                   List<String> failures) {
        HeaderTransport paper = tryResolvePaperHeader(player,failures);
        if (paper != null) {
            return paper;
        }
        HeaderTransport modern = tryResolveModernNmsHeader(handleMethod,handleClass,failures);
        if (modern != null) {
            return modern;
        }
        return tryResolveLegacyNmsHeader(handleMethod,handleClass,failures);
    }

    private PlayerInfoTransport resolvePlayerInfoTransport(Player viewer,Method handleMethod,
                                                           Class<?> handleClass,String packageName,
                                                           List<String> failures) {
        PlayerInfoTransport modern = tryResolveModernNmsPlayerInfo(handleMethod,handleClass,failures);
        if (modern != null) {
            return modern;
        }
        PlayerInfoTransport paper = tryResolvePaperPlayerInfo(viewer,failures);
        if (paper != null) {
            return paper;
        }
        return tryResolveLegacyNmsPlayerInfo(handleMethod,handleClass,packageName,failures);
    }

    private HeaderTransport tryResolvePaperHeader(Player player,List<String> failures) {
        Method combined = findMethod(player.getClass(),"setPlayerListHeaderFooter",
                String.class,String.class);
        if (combined == null) {
            combined = findMethod(Player.class,"setPlayerListHeaderFooter",String.class,String.class);
        }
        if (combined != null) {
            return new PaperHeaderTransport(combined,null,null);
        }
        Method header = findMethod(player.getClass(),"setPlayerListHeader",String.class);
        Method footer = findMethod(player.getClass(),"setPlayerListFooter",String.class);
        if (header == null) {
            header = findMethod(Player.class,"setPlayerListHeader",String.class);
        }
        if (footer == null) {
            footer = findMethod(Player.class,"setPlayerListFooter",String.class);
        }
        if (header != null && footer != null) {
            return new PaperHeaderTransport(null,header,footer);
        }
        failures.add("Paper setPlayerListHeaderFooter API 不存在");
        return null;
    }

    private HeaderTransport tryResolveModernNmsHeader(Method handleMethod,Class<?> handleClass,List<String> failures) {
        try {
            Class<?> packetClass = loadClass(handleClass,MODERN_PACKET_CLASS);
            ConnectionHandle connection = findConnection(handleClass,"send",packetClass,
                    MODERN_CONNECTION_FIELD);
            if (connection == null) {
                failures.add("现代 NMS 缺少 connection 字段或 send(Packet) 方法");
                return null;
            }
            Method componentFactory = findModernComponentFactory(handleClass);
            if (componentFactory == null) {
                failures.add("现代 NMS 缺少 CraftChatMessage 组件转换方法");
                return null;
            }
            Class<?> tabPacketClass = loadClass(handleClass,MODERN_TAB_PACKET_CLASS);
            Constructor<?> constructor = findHeaderPacketConstructor(tabPacketClass,
                    componentFactory.getReturnType());
            if (constructor == null) {
                failures.add("ClientboundTabListPacket 缺少双组件构造器");
                return null;
            }
            return new ModernNmsHeaderTransport(handleMethod,connection,componentFactory,constructor);
        } catch (Exception e) {
            failures.add("现代 NMS 页眉页脚不可用：" + rootMessage(e));
            return null;
        } catch (LinkageError e) {
            failures.add("现代 NMS 页眉页脚不可用：" + rootMessage(e));
            return null;
        }
    }

    private HeaderTransport tryResolveLegacyNmsHeader(Method handleMethod,Class<?> handleClass,
                                                      List<String> failures) {
        try {
            String packageName = packageNameOf(handleClass);
            if (packageName.isEmpty()) {
                failures.add("1.8.8 NMS 玩家句柄缺少包名");
                return null;
            }
            Class<?> packetClass = loadClass(handleClass,packageName + ".Packet");
            ConnectionHandle connection = findConnection(handleClass,"sendPacket",packetClass,
                    LEGACY_CONNECTION_FIELD);
            if (connection == null) {
                failures.add("1.8.8 NMS 缺少 playerConnection 字段或 sendPacket(Packet) 方法");
                return null;
            }
            Class<?> serializerClass = loadClass(handleClass,
                    packageName + ".IChatBaseComponent$ChatSerializer");
            Method deserialize = findMethod(serializerClass,"a",String.class);
            if (deserialize == null) {
                failures.add("1.8.8 NMS IChatBaseComponent$ChatSerializer.a(String) 不存在");
                return null;
            }
            Class<?> headerClass = loadClass(handleClass,
                    packageName + ".PacketPlayOutPlayerListHeaderFooter");
            Field headerField = requiredField(headerClass,"a");
            Field footerField = requiredField(headerClass,"b");
            return new LegacyNmsHeaderTransport(handleMethod,connection,deserialize,
                    headerClass,headerField,footerField);
        } catch (Exception e) {
            failures.add("1.8.8 NMS 页眉页脚不可用：" + rootMessage(e));
            return null;
        } catch (LinkageError e) {
            failures.add("1.8.8 NMS 页眉页脚不可用：" + rootMessage(e));
            return null;
        }
    }

    private PlayerInfoTransport tryResolveModernNmsPlayerInfo(Method handleMethod,Class<?> handleClass,
                                                              List<String> failures) {
        //优先直接发送 UPDATE_LISTED，保持旧版 REMOVE_PLAYER/ADD_PLAYER 语义且不修改 Paper 的 unlistedEntities
        try {
            Class<?> packetClass = loadClass(handleClass,MODERN_PACKET_CLASS);
            ConnectionHandle connection = findConnection(handleClass,"send",packetClass,
                    MODERN_CONNECTION_FIELD);
            if (connection == null) {
                failures.add("现代 NMS 缺少 connection 字段或 send(Packet) 方法");
                return null;
            }
            Class<?> playerInfoClass = loadClass(handleClass,MODERN_PLAYER_INFO_CLASS);
            Method updateListed = findMethod(playerInfoClass,"updateListed",UUID.class,boolean.class);
            if (updateListed == null) {
                failures.add("ClientboundPlayerInfoUpdatePacket 缺少 updateListed(UUID, boolean)");
                return null;
            }
            return new ModernNmsPlayerInfoTransport(handleMethod,connection,updateListed);
        } catch (Exception e) {
            failures.add("现代 NMS 玩家信息不可用：" + rootMessage(e));
            return null;
        } catch (LinkageError e) {
            failures.add("现代 NMS 玩家信息不可用：" + rootMessage(e));
            return null;
        }
    }

    private PlayerInfoTransport tryResolvePaperPlayerInfo(Player viewer,List<String> failures) {
        //现代 NMS 路径不可用时回退到 Paper 公开 API
        Method unlist = findMethod(viewer.getClass(),"unlistPlayer",Player.class);
        Method list = findMethod(viewer.getClass(),"listPlayer",Player.class);
        if (unlist == null) {
            unlist = findMethod(Player.class,"unlistPlayer",Player.class);
        }
        if (list == null) {
            list = findMethod(Player.class,"listPlayer",Player.class);
        }
        if (unlist != null && list != null) {
            return new PaperPlayerInfoTransport(unlist,list);
        }
        failures.add("Paper listPlayer/unlistPlayer API 不存在");
        return null;
    }

    private PlayerInfoTransport tryResolveLegacyNmsPlayerInfo(Method handleMethod,Class<?> handleClass,
                                                              String packageName,List<String> failures) {
        try {
            Class<?> packetClass = loadClass(handleClass,packageName + ".Packet");
            ConnectionHandle connection = findConnection(handleClass,"sendPacket",packetClass,
                    LEGACY_CONNECTION_FIELD);
            if (connection == null) {
                failures.add("1.8.8 NMS 缺少 playerConnection 字段或 sendPacket(Packet) 方法");
                return null;
            }
            Class<?> playerInfoClass = loadClass(handleClass,
                    packageName + ".PacketPlayOutPlayerInfo");
            Class<?> actionClass = loadClass(handleClass,
                    packageName + ".PacketPlayOutPlayerInfo$EnumPlayerInfoAction");
            Method actionValueOf = findMethod(actionClass,"valueOf",String.class);
            if (actionValueOf == null) {
                failures.add("1.8.8 NMS PacketPlayOutPlayerInfo$EnumPlayerInfoAction.valueOf 不存在");
                return null;
            }
            Constructor<?> constructor = findPlayerInfoConstructor(playerInfoClass);
            return new LegacyNmsPlayerInfoTransport(handleMethod,connection,actionValueOf,constructor);
        } catch (Exception e) {
            failures.add("1.8.8 NMS 玩家信息不可用：" + rootMessage(e));
            return null;
        } catch (LinkageError e) {
            failures.add("1.8.8 NMS 玩家信息不可用：" + rootMessage(e));
            return null;
        }
    }

    private ConnectionHandle findConnection(Class<?> handleClass,String methodName,Class<?> packetClass,
                                            String preferredFieldName) {
        Field preferred = findField(handleClass,preferredFieldName);
        ConnectionHandle preferredHandle = connectionHandle(preferred,methodName,packetClass);
        if (preferredHandle != null) {
            return preferredHandle;
        }
        Class<?> current = handleClass;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                ConnectionHandle candidate = connectionHandle(field,methodName,packetClass);
                if (candidate != null) {
                    return candidate;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private ConnectionHandle connectionHandle(Field field,String methodName,Class<?> packetClass) {
        if (field == null || Modifier.isStatic(field.getModifiers())) {
            return null;
        }
        Method method = findPacketMethod(field.getType(),methodName,packetClass);
        if (method == null) {
            return null;
        }
        field.setAccessible(true);
        return new ConnectionHandle(field,method);
    }

    private Method findPacketMethod(Class<?> type,String name,Class<?> packetClass) {
        if (type == null || packetClass == null) {
            return null;
        }
        Method exact = findMethod(type,name,packetClass);
        if (exact != null) {
            return exact;
        }
        for (Method method : type.getMethods()) {
            if (!name.equals(method.getName())) {
                continue;
            }
            Class<?>[] parameterTypes = method.getParameterTypes();
            if (parameterTypes.length == 1 && parameterTypes[0].isAssignableFrom(packetClass)) {
                return method;
            }
        }
        return null;
    }

    private Method findModernComponentFactory(Class<?> handleClass) {
        try {
            Class<?> craftChat = loadClass(handleClass,CRAFT_CHAT_MESSAGE_CLASS);
            Method method = findMethod(craftChat,"fromStringOrEmpty",String.class);
            if (method == null) {
                method = findMethod(craftChat,"fromStringOrNull",String.class);
            }
            return method;
        } catch (Exception ignored) {
            return null;
        } catch (LinkageError ignored) {
            return null;
        }
    }

    private Constructor<?> findHeaderPacketConstructor(Class<?> packetClass,Class<?> componentClass) {
        try {
            return packetClass.getConstructor(componentClass,componentClass);
        } catch (NoSuchMethodException ignored) {
            for (Constructor<?> constructor : packetClass.getConstructors()) {
                Class<?>[] parameterTypes = constructor.getParameterTypes();
                if (parameterTypes.length == 2
                        && parameterTypes[0].isAssignableFrom(componentClass)
                        && parameterTypes[1].isAssignableFrom(componentClass)) {
                    return constructor;
                }
            }
            return null;
        }
    }

    private Constructor<?> findPlayerInfoConstructor(Class<?> playerInfoClass)
            throws NoSuchMethodException {
        for (Constructor<?> constructor : playerInfoClass.getConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 2 && types[1].isArray()) {
                return constructor;
            }
        }
        throw new NoSuchMethodException("PacketPlayOutPlayerInfo 缺少数组构造器");
    }

    private Field requiredField(Class<?> type,String name) throws NoSuchFieldException {
        Field field = findField(type,name);
        if (field == null) {
            throw new NoSuchFieldException(type.getSimpleName() + "." + name);
        }
        return field;
    }

    private Field findField(Class<?> type,String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private Method findMethod(Class<?> type,String name,Class<?>... parameterTypes) {
        if (type == null) {
            return null;
        }
        try {
            return type.getMethod(name,parameterTypes);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private Class<?> loadClass(Class<?> anchor,String name) throws ClassNotFoundException {
        ClassLoader loader = anchor == null ? null : anchor.getClassLoader();
        if (loader != null) {
            try {
                return Class.forName(name,false,loader);
            } catch (ClassNotFoundException ignored) {
                //回退到插件默认类加载器委托链
            }
        }
        return Class.forName(name);
    }

    private String packageNameOf(Class<?> type) {
        Package packageObject = type.getPackage();
        return packageObject == null ? "" : packageObject.getName();
    }

    private String safeServerVersion() {
        try {
            String name = Bukkit.getServer().getName();
            String version = Bukkit.getServer().getVersion();
            String safeName = name == null ? "" : name.trim();
            String safeVersion = version == null || version.trim().isEmpty() ? "未知版本" : version.trim();
            return safeName.isEmpty() ? safeVersion : safeName + " " + safeVersion;
        } catch (Exception | LinkageError ignored) {
            return "未知版本";
        }
    }

    private void logSelection(PacketTransportPlan selected,String serverVersion,String handleClassName,
                              String headerFailure,String playerInfoFailure) {
        String detail = selected.describe()
                + "（服务端=" + serverVersion + "，句柄=" + handleClassName + "）";
        if (selected.isFullySupported()) {
            logger.info("MoBoxGame-Tab 数据包通道：" + detail);
            return;
        }
        StringBuilder reasons = new StringBuilder();
        if (headerFailure != null && !headerFailure.isEmpty()) {
            reasons.append("页眉页脚：").append(headerFailure);
        }
        if (playerInfoFailure != null && !playerInfoFailure.isEmpty()) {
            if (reasons.length() > 0) {
                reasons.append("；");
            }
            reasons.append("玩家信息：").append(playerInfoFailure);
        }
        logger.warn("MoBoxGame-Tab 数据包通道降级：" + detail
                + (reasons.length() == 0 ? "" : "；" + reasons));
    }

    private void warnOnce(String key,String message) {
        if (warningCache.add(key)) {
            logger.warn(message);
        }
    }

    private static String join(Collection<String> values,String separator) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (value == null || value.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(separator);
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof InvocationTargetException) {
            Throwable cause = ((InvocationTargetException) current).getTargetException();
            if (cause == null) {
                break;
            }
            current = cause;
        }
        if (current == null) {
            return "未知异常";
        }
        String message = current.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return current.getClass().getName();
        }
        return current.getClass().getName() + ": " + message;
    }

    private interface HeaderTransport {
        PacketTransportPlan.HeaderPath path();

        boolean send(Player player,String header,String footer) throws Exception;
    }

    private interface PlayerInfoTransport {
        PacketTransportPlan.PlayerInfoPath path();

        boolean send(Player viewer,Collection<? extends Player> targets,boolean add) throws Exception;
    }

    private static final class PaperHeaderTransport implements HeaderTransport {
        private final Method combinedMethod;
        private final Method headerMethod;
        private final Method footerMethod;

        private PaperHeaderTransport(Method combinedMethod,Method headerMethod,Method footerMethod) {
            this.combinedMethod = combinedMethod;
            this.headerMethod = headerMethod;
            this.footerMethod = footerMethod;
        }

        @Override
        public PacketTransportPlan.HeaderPath path() {
            return PacketTransportPlan.HeaderPath.PAPER_API;
        }

        @Override
        public boolean send(Player player,String header,String footer) throws Exception {
            if (combinedMethod != null) {
                combinedMethod.invoke(player,header,footer);
            } else {
                headerMethod.invoke(player,header);
                footerMethod.invoke(player,footer);
            }
            return true;
        }
    }

    private static final class ModernNmsHeaderTransport implements HeaderTransport {
        private final Method getHandleMethod;
        private final ConnectionHandle connection;
        private final Method componentFactory;
        private final Constructor<?> packetConstructor;

        private ModernNmsHeaderTransport(Method getHandleMethod,ConnectionHandle connection,
                                         Method componentFactory,Constructor<?> packetConstructor) {
            this.getHandleMethod = getHandleMethod;
            this.connection = connection;
            this.componentFactory = componentFactory;
            this.packetConstructor = packetConstructor;
        }

        @Override
        public PacketTransportPlan.HeaderPath path() {
            return PacketTransportPlan.HeaderPath.MODERN_NMS;
        }

        @Override
        public boolean send(Player player,String header,String footer) throws Exception {
            Object headerComponent = componentFactory.invoke(null,header);
            Object footerComponent = componentFactory.invoke(null,footer);
            Object packet = packetConstructor.newInstance(headerComponent,footerComponent);
            Object handle = getHandleMethod.invoke(player);
            connection.send(handle,packet);
            return true;
        }
    }

    private static final class LegacyNmsHeaderTransport implements HeaderTransport {
        private final Method getHandleMethod;
        private final ConnectionHandle connection;
        private final Method chatDeserializeMethod;
        private final Class<?> headerFooterClass;
        private final Field headerField;
        private final Field footerField;

        private LegacyNmsHeaderTransport(Method getHandleMethod,ConnectionHandle connection,
                                         Method chatDeserializeMethod,Class<?> headerFooterClass,
                                         Field headerField,Field footerField) {
            this.getHandleMethod = getHandleMethod;
            this.connection = connection;
            this.chatDeserializeMethod = chatDeserializeMethod;
            this.headerFooterClass = headerFooterClass;
            this.headerField = headerField;
            this.footerField = footerField;
        }

        @Override
        public PacketTransportPlan.HeaderPath path() {
            return PacketTransportPlan.HeaderPath.LEGACY_1_8;
        }

        @Override
        public boolean send(Player player,String header,String footer) throws Exception {
            Object headerComponent = chatDeserializeMethod.invoke(null,LegacyJson.text(header));
            Object footerComponent = chatDeserializeMethod.invoke(null,LegacyJson.text(footer));
            Object packet = headerFooterClass.newInstance();
            headerField.set(packet,headerComponent);
            footerField.set(packet,footerComponent);
            Object handle = getHandleMethod.invoke(player);
            connection.send(handle,packet);
            return true;
        }
    }

    private static final class ModernNmsPlayerInfoTransport implements PlayerInfoTransport {
        private final Method getHandleMethod;
        private final ConnectionHandle connection;
        private final Method updateListedMethod;

        private ModernNmsPlayerInfoTransport(Method getHandleMethod,ConnectionHandle connection,
                                             Method updateListedMethod) {
            this.getHandleMethod = getHandleMethod;
            this.connection = connection;
            this.updateListedMethod = updateListedMethod;
        }

        @Override
        public PacketTransportPlan.PlayerInfoPath path() {
            return PacketTransportPlan.PlayerInfoPath.MODERN_NMS;
        }

        @Override
        public boolean send(Player viewer,Collection<? extends Player> targets,boolean add) throws Exception {
            Object handle = getHandleMethod.invoke(viewer);
            Object connectionObject = connection.connectionOf(handle);
            boolean sent = false;
            for (Player target : targets) {
                if (target == null || !target.isOnline()) {
                    continue;
                }
                Object packet = updateListedMethod.invoke(null,target.getUniqueId(),Boolean.valueOf(add));
                connection.sendTo(connectionObject,packet);
                sent = true;
            }
            return sent;
        }
    }

    private static final class PaperPlayerInfoTransport implements PlayerInfoTransport {
        private final Method unlistMethod;
        private final Method listMethod;

        private PaperPlayerInfoTransport(Method unlistMethod,Method listMethod) {
            this.unlistMethod = unlistMethod;
            this.listMethod = listMethod;
        }

        @Override
        public PacketTransportPlan.PlayerInfoPath path() {
            return PacketTransportPlan.PlayerInfoPath.PAPER_API;
        }

        @Override
        public boolean send(Player viewer,Collection<? extends Player> targets,boolean add) throws Exception {
            Method method = add ? listMethod : unlistMethod;
            boolean sent = false;
            Throwable firstFailure = null;
            for (Player target : targets) {
                if (target == null || !target.isOnline()) {
                    continue;
                }
                try {
                    Object result = method.invoke(viewer,target);
                    if (!(result instanceof Boolean) || ((Boolean) result).booleanValue()) {
                        sent = true;
                    }
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getTargetException() == null ? e : e.getTargetException();
                    if (firstFailure == null) {
                        firstFailure = cause;
                    }
                } catch (Exception e) {
                    if (firstFailure == null) {
                        firstFailure = e;
                    }
                }
            }
            if (firstFailure != null) {
                throw new IllegalStateException("Paper 玩家信息 API 部分失败：" + rootMessage(firstFailure));
            }
            return sent;
        }
    }

    private static final class LegacyNmsPlayerInfoTransport implements PlayerInfoTransport {
        private final Method getHandleMethod;
        private final ConnectionHandle connection;
        private final Method actionValueOf;
        private final Constructor<?> playerInfoConstructor;

        private LegacyNmsPlayerInfoTransport(Method getHandleMethod,ConnectionHandle connection,
                                             Method actionValueOf,Constructor<?> playerInfoConstructor) {
            this.getHandleMethod = getHandleMethod;
            this.connection = connection;
            this.actionValueOf = actionValueOf;
            this.playerInfoConstructor = playerInfoConstructor;
        }

        @Override
        public PacketTransportPlan.PlayerInfoPath path() {
            return PacketTransportPlan.PlayerInfoPath.LEGACY_1_8;
        }

        @Override
        public boolean send(Player viewer,Collection<? extends Player> targets,boolean add) throws Exception {
            Object actionValue = actionValueOf.invoke(null,add ? ACTION_ADD : ACTION_REMOVE);
            Object handleArray = Array.newInstance(getHandleMethod.getReturnType(),targets.size());
            int index = 0;
            for (Player target : targets) {
                if (target == null || !target.isOnline()) {
                    continue;
                }
                Array.set(handleArray,index,getHandleMethod.invoke(target));
                index++;
            }
            if (index == 0) {
                return false;
            }
            Object trimmed;
            if (index == targets.size()) {
                trimmed = handleArray;
            } else {
                trimmed = Array.newInstance(getHandleMethod.getReturnType(),index);
                System.arraycopy(handleArray,0,trimmed,0,index);
            }
            Object packet = playerInfoConstructor.newInstance(actionValue,trimmed);
            Object handle = getHandleMethod.invoke(viewer);
            connection.send(handle,packet);
            return true;
        }
    }

    private static final class ConnectionHandle {
        private final Field connectionField;
        private final Method sendMethod;

        private ConnectionHandle(Field connectionField,Method sendMethod) {
            this.connectionField = connectionField;
            this.sendMethod = sendMethod;
        }

        private Object connectionOf(Object handle) throws IllegalAccessException {
            Object connection = connectionField.get(handle);
            if (connection == null) {
                throw new IllegalStateException("连接字段 " + connectionField.getName() + " 为 null");
            }
            return connection;
        }

        private void send(Object handle,Object packet) throws Exception {
            sendTo(connectionOf(handle),packet);
        }

        private void sendTo(Object connection,Object packet) throws Exception {
            sendMethod.invoke(connection,packet);
        }
    }
}