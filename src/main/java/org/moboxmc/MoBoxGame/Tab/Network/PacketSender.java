package org.moboxmc.MoBoxGame.Tab.Network;

import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Util.LegacyJson;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spigot 1.8.8 原生命名数据包发送器。
 *
 * 服务端版本固定为 1.8.8，使用 v1_8_R3 数据包；ViaVersion 会把 1.8 数据包
 * 翻译给上游现代客户端，因此插件不需要直接适配现代协议包 ID。
 */
public final class PacketSender {
    private static final String ACTION_ADD = "ADD_PLAYER";
    private static final String ACTION_REMOVE = "REMOVE_PLAYER";

    private final LibLogger logger;
    private final Set<String> warningCache;
    private volatile boolean initialized;
    private volatile boolean supported;
    private Method getHandleMethod;
    private Field connectionField;
    private Method sendPacketMethod;
    private Method chatDeserializeMethod;
    private Class<?> headerFooterClass;
    private Field headerField;
    private Field footerField;
    private Class<?> playerInfoClass;
    private Class<?> playerInfoActionClass;
    private Method playerInfoActionValueOf;
    private Constructor<?> playerInfoConstructor;

    public PacketSender(LibLogger logger) {
        this.logger = logger;
        this.warningCache = Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    }

    public boolean sendHeaderFooter(Player player,String header,String footer) {
        initialize(player);
        if (!supported) {
            return false;
        }
        try {
            Object headerComponent = chatDeserializeMethod.invoke(null,LegacyJson.text(header));
            Object footerComponent = chatDeserializeMethod.invoke(null,LegacyJson.text(footer));
            Object packet = headerFooterClass.newInstance();
            headerField.set(packet,headerComponent);
            footerField.set(packet,footerComponent);
            return sendPacket(player,packet);
        } catch (Exception e) {
            warnOnce("header","发送 Tab 标题数据包失败：" + e.getMessage());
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
        initialize(viewer);
        if (!supported || targets == null || targets.isEmpty()) {
            return false;
        }
        try {
            Object actionValue = playerInfoActionValueOf.invoke(null,action);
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
            return sendPacket(viewer,packet);
        } catch (Exception e) {
            warnOnce("player-info","发送 Tab 玩家信息数据包失败：" + e.getMessage());
            return false;
        }
    }

    private boolean sendPacket(Player player,Object packet) {
        try {
            Object handle = getHandleMethod.invoke(player);
            Object connection = connectionField.get(handle);
            sendPacketMethod.invoke(connection,packet);
            return true;
        } catch (Exception e) {
            warnOnce("send","发送 Tab 数据包失败：" + e.getMessage());
            return false;
        }
    }

    private void initialize(Player player) {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            try {
                Method handleMethod = player.getClass().getMethod("getHandle");
                Class<?> entityPlayerClass = handleMethod.getReturnType();
                String packageName = entityPlayerClass.getPackage().getName();
                Field connection = findField(entityPlayerClass,"playerConnection");
                if (connection == null) {
                    throw new IllegalStateException("缺少 playerConnection 字段");
                }
                Class<?> packetClass = Class.forName(packageName + ".Packet");
                Method sendPacket = connection.getType().getMethod("sendPacket",packetClass);
                Class<?> chatSerializer = Class.forName(packageName + ".IChatBaseComponent$ChatSerializer");
                Method deserialize = chatSerializer.getMethod("a",String.class);

                Class<?> headerClass = Class.forName(packageName + ".PacketPlayOutPlayerListHeaderFooter");
                Field header = requiredField(headerClass,"a");
                Field footer = requiredField(headerClass,"b");

                Class<?> infoClass = Class.forName(packageName + ".PacketPlayOutPlayerInfo");
                Class<?> actionClass = Class.forName(packageName
                        + ".PacketPlayOutPlayerInfo$EnumPlayerInfoAction");
                Method actionValueOf = actionClass.getMethod("valueOf",String.class);
                Constructor<?> infoConstructor = findPlayerInfoConstructor(infoClass);

                getHandleMethod = handleMethod;
                connectionField = connection;
                sendPacketMethod = sendPacket;
                chatDeserializeMethod = deserialize;
                headerFooterClass = headerClass;
                headerField = header;
                footerField = footer;
                playerInfoClass = infoClass;
                playerInfoActionClass = actionClass;
                playerInfoActionValueOf = actionValueOf;
                playerInfoConstructor = infoConstructor;
                supported = true;
            } catch (Exception e) {
                supported = false;
                warnOnce("init","当前服务端无法使用 Spigot 1.8.8 原生 Tab 数据包：" + e.getMessage());
            } finally {
                initialized = true;
            }
        }
    }

    private Constructor<?> findPlayerInfoConstructor(Class<?> infoClass) throws NoSuchMethodException {
        for (Constructor<?> constructor : infoClass.getConstructors()) {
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

    private void warnOnce(String key,String message) {
        if (warningCache.add(key)) {
            logger.warn(message);
        }
    }
}