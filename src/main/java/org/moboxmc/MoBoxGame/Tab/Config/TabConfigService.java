package org.moboxmc.MoBoxGame.Tab.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigException;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigService;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Tab 插件自己的配置服务。
 *
 * Lib 的 ConfigTemplate 从 Lib ClassLoader 读取资源，无法看到业务插件 JAR 中的
 * moboxgame/tab 模板。因此这里使用 Tab 自身 ClassLoader 释放模板，再复用 Lib 的
 * YamlConfig 读取与热重载能力。
 */
public final class TabConfigService implements ConfigService {
    private final Path dataDirectory;
    private final String messagesResource;
    private YamlConfig config;
    private YamlConfig messages;
    private Path messagesPath;

    public TabConfigService(Path dataDirectory,String configResource,String messagesResource) {
        if (dataDirectory == null) {
            throw new ConfigException("数据目录不能为空");
        }
        this.dataDirectory = dataDirectory.toAbsolutePath().normalize();
        this.messagesResource = messagesResource;
        Path configPath = this.dataDirectory.resolve("config.yml");
        copyIfMissing(configPath,configResource);
        this.config = new YamlConfig(configPath);
        String messagesFile = this.config.getString("messages.file","messages.yml");
        this.messagesPath = resolveInsideDataDirectory(messagesFile);
        copyIfMissing(this.messagesPath,messagesResource);
        this.messages = new YamlConfig(this.messagesPath);
    }

    private Path resolveInsideDataDirectory(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            fileName = "messages.yml";
        }
        Path resolved = dataDirectory.resolve(fileName).normalize();
        if (!resolved.startsWith(dataDirectory)) {
            throw new ConfigException("消息文件必须位于数据目录内：" + fileName);
        }
        return resolved;
    }

    private void copyIfMissing(Path target,String resourcePath) {
        if (Files.exists(target)) {
            return;
        }
        Path parent = target.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new ConfigException("创建配置目录失败：" + parent,e);
            }
        }
        InputStream input = null;
        try {
            input = TabConfigService.class.getClassLoader().getResourceAsStream(resourcePath);
            if (input == null) {
                throw new ConfigException("找不到内置配置模板：" + resourcePath);
            }
            Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ConfigException("释放配置模板失败：" + target,e);
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                    //关闭失败不覆盖原始异常
                }
            }
        }
    }

    @Override
    public Path getDataDirectory() {
        return dataDirectory;
    }

    @Override
    public Config getConfig() {
        return config;
    }

    @Override
    public Config getMessages() {
        return messages;
    }

    @Override
    public void reload() {
        this.config.reload();
        String messagesFile = this.config.getString("messages.file","messages.yml");
        Path newMessagesPath = resolveInsideDataDirectory(messagesFile);
        if (!newMessagesPath.equals(this.messagesPath)) {
            copyIfMissing(newMessagesPath,messagesResource);
            this.messagesPath = newMessagesPath;
            this.messages = new YamlConfig(newMessagesPath);
        } else {
            this.messages.reload();
        }
    }
}