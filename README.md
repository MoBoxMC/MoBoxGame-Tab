# MoBoxGame-Tab

MoBoxGame 系列 Spigot 通用 Tab 列表插件，为大堂服、小游戏服和生存服提供可配置的标题、底部、玩家列表名称与排序。

## 功能

- 标题与底部全部由配置维护，默认每 20 tick 刷新一次。
- 默认四行布局：一行标题 + 三行底部。
- 兼容 Spigot/Paper 1.8.8 与 Paper 26.3；1.8.8 可通过 ViaVersion 兼容上游现代客户端。
- 支持颜色代码、内置占位符与 PlaceholderAPI 变量。
- 支持 BungeeCord 大厅在线与全服在线人数缓存。
- 玩家列表名称默认显示头衔、`Lv.`、玩家名和绿色延迟；Title 缺失时自动隐藏头衔。
- 支持按玩家名、业务权限或 VIP 等级合成权重排序，也支持关闭排序。
- 支持 `/tab toggle` 个人显示开关，以及管理员热重载和状态查看。
- 可选读取 MoBoxGame-Title、MoBoxGame-Points、MoBoxGame-Level、MoBoxGame-VIP、LuckPerms 与 PlaceholderAPI。
- 可选插件缺失或读取失败时使用配置默认值，不影响插件启动。
- 不需要数据库，不使用 Redis。

## 安装

### 环境要求

- Spigot 或 Paper 1.8.8（Java 8）
- 或 Paper 26.3（运行环境按服务端要求准备 Java；插件本身仍按 Java 8 编译）
- 必需插件 `MoBoxGame-Lib-Spigot`
- 可选插件 `MoBoxGame-Title`、`MoBoxGame-Points`、`MoBoxGame-Level`、`MoBoxGame-VIP`、`LuckPerms`、`PlaceholderAPI`

### 安装范围

MoBoxGame-Tab 只安装在大堂服及大厅以下的后端服务器，例如：

- Lobby
- Hunter
- DeathSwap
- BedWars
- 生存服

不要安装在 Login 服或 BungeeCord 代理端。

### 安装步骤

1. 将 `MoBoxGame-Lib-Spigot-*.jar` 和 `MoBoxGame-Tab.jar` 放入服务器 `plugins/` 目录。
2. 启动一次服务器。
3. 在 `plugins/MoBoxGame-Lib/config.yml` 设置当前服务器的 `server-id`，例如 `lobby-01`、`hunter-01`。
4. 编辑 `plugins/MoBoxGame-Tab/config.yml` 的标题、底部、玩家名称与可选插件设置。
5. 执行 `/tab reload`，或重启服务器。

```text
plugins/
├─ MoBoxGame-Lib-Spigot-*.jar
├─ MoBoxGame-Tab.jar
├─ MoBoxGame-Tab/
│  ├─ config.yml
│  └─ messages.yml
└─ MoBoxGame-Lib/
   └─ config.yml
```

`MoBoxGame-Lib` 是必需依赖，缺少时 MoBoxGame-Tab 不会启用。

## 配置

首次启动会在 `plugins/MoBoxGame-Tab/` 生成：

- `config.yml`
- `messages.yml`

配置文件带完整中文注释。升级插件时只在文件不存在时重新生成，不会覆盖已有配置，也不会删除自定义键。

### 主要配置

| 配置 | 说明 |
| --- | --- |
| `config-version` | 配置结构版本，当前为 1 |
| `tab.default-enabled` | 玩家首次进入时是否默认显示自定义 Tab |
| `tab.update-interval-ticks` | 刷新周期，默认 20 tick，即 1 秒 |
| `tab.blank-line` | 空行占位内容，默认一个空格 |
| `tab.max-header-lines` | 标题最多行数，范围 1-3 |
| `tab.max-footer-lines` | 底部最多行数，范围 1-3 |
| `tab.header-lines` | 标题行列表 |
| `tab.footer-lines` | 底部行列表 |
| `player-list.enabled` | 是否改写玩家列表名称 |
| `player-list.name-format` | 玩家列表名称模板 |
| `player-list.max-visible-length` | 名称最多可见字符数，范围 1-64，默认 40 |
| `sort.mode` | `player-name`、`permission`、`vip` 或 `none`，默认 `vip` |
| `sort.default-weight` | 权限排序的默认权重 |
| `sort.permission-weights` | owner/admin 等业务权限权重 |
| `sort.vip-level-weights` | VIP 1-6 等级排序权重 |
| `format` | 时间、日期、VIP 到期时间、点券和 TPS 格式 |
| `placeholders.online-counts` | BungeeCord 大厅在线与全服在线查询 |
| `defaults` | 未知或不可用占位符的回退值 |
| `integrations` | 点券、等级、VIP、LuckPerms 与 PlaceholderAPI 开关 |

### 默认与多行布局

默认配置使用一行标题和三行底部：

```yaml
tab:
  header-lines:
    - "&b&lMoBoxGame &7| &b墨盒次元"
  footer-lines:
    - "&7当前服务器：&f{server}"
    - "&7大厅在线：&a{lobby_online} &8| &7全服在线：&a{global_online}"
    - "&7欢迎来到 &b墨盒次元"
```

默认布局不显示点券、VIP、TPS、日期或删除线。`{points}`、`{vip}`、`{tps}`、`{date}` 等占位符仍然支持，只是默认布局不再使用。

需要更多行时仍可扩展，但建议保持简短：

```yaml
tab:
  max-header-lines: 3
  max-footer-lines: 3
  header-lines:
    - "&b&lMoBoxGame &7| &b墨盒次元"
    - "&f欢迎"
  footer-lines:
    - "&7当前服务器：&f{server}"
    - "&7大厅在线：&a{lobby_online} &8| &7全服在线：&a{global_online}"
    - "&7欢迎来到 &b墨盒次元"
```

空字符串行会替换为 `tab.blank-line`。

### 玩家列表名称

`player-list.name-format` 可使用：

- `{title_colored}`：MoBoxGame-Title 当前头衔，通常已自带尾随空格
- `{role}`：Hunter 或后续小游戏提供的无颜色身份文本
- `{role_colored}`：Hunter 或后续小游戏提供的彩色身份文本
- `{role_id}`：当前小游戏身份 ID
- `{player}`：玩家名
- `{display_name}`：服务器显示名
- `{points}`：点券
- `{level}`：等级
- `{vip}`：VIP 名称
- `{lp_prefix}`：LuckPerms 前缀
- `{lp_suffix}`：LuckPerms 后缀
- `{lp_group}`：LuckPerms 主组

默认格式：

```yaml
player-list:
  enabled: true
  name-format: "{title_colored}&7[&aLv.{level}&7] &f{player} &a{ping}ms"
  max-visible-length: 40
```

`{title_colored}` 未安装 Title 或当前头衔不可用时回退为空字符串，不会显示原占位符。名称仍会保留 `Lv.`、玩家名和绿色延迟。

`40` 按 1.8 Tab 单列可用宽度设置，能覆盖常见玩家名与短头衔。中文头衔较长或玩家名接近 16 字符时仍可能被裁切，建议改用更短格式或把上限降到 `32`。

1.8 Tab 宽度有限。若完整头衔导致名称被裁切，建议缩短：

```yaml
player-list:
  name-format: "&7[&aLv.{level}&7] &f{player} &a{ping}ms"
  max-visible-length: 32
```

```yaml
player-list:
  name-format: "&f{player}"
  max-visible-length: 24
```

### Hunter 与小游戏身份

Lobby 继续使用默认 `player-list.name-format`，不显示身份字段。只有 Hunter 及后续小游戏服务器需要在自己的 `config.yml` 中配置，例如：

```yaml
player-list:
  enabled: true
  name-format: "{title_colored}&7[&aLv.{level}&7] &f{player} {role_colored} &a{ping}ms"
  max-visible-length: 40
```

- `{role}`：无颜色身份文本。
- `{role_colored}`：带颜色身份文本。
- `{role_id}`：身份 ID。
- 等待、正式、逃跑者、猎人等具体角色由对应小游戏插件提供。
- 未安装游戏插件或游戏插件未返回对应字段时，三个占位符都回退为空字符串，不会出现 `?` 或原占位符。
- 默认名称格式和默认 header/footer 保持不变，不需要修改 Lobby 配置。
### 大厅与全服在线人数

```yaml
placeholders:
  online-counts:
    enabled: true
    refresh-interval-seconds: 5
    lobby-servers:
      - "lobby-01"
      - "lobby-02"
      - "lobby-03"
```

- `{lobby_online}` 查询 `lobby-servers` 中的 Bungee 服务器并求和。
- `{global_online}` 使用 BungeeCord `PlayerCount` 的 `ALL`。
- 查询结果会缓存，默认每 5 秒刷新。
- 请求失败、缓存过期或 `lobby-servers` 留空时，对应占位符回退当前服务器 `{online}`。
- 在游戏服和生存服上，必须把 Bungee 中真实的大厅服务器名称写入 `lobby-servers`，否则大厅在线会回退为当前服务器人数。

### 排序

默认使用 VIP 排序：

```yaml
sort:
  mode: vip
  default-weight: 0
  permission-weights:
    moboxgame.tab.sort.owner: 1000
    moboxgame.tab.sort.admin: 900
  vip-level-weights:
    6: 600
    5: 500
    4: 400
    3: 300
    2: 200
    1: 100
```

`vip` 模式下：

```text
最终排序权重 = 最高业务权限权重 + 当前生效 VIP 等级权重
```

- 最高权重优先，同权重按玩家名升序，同名再按 UUID 稳定排序。
- owner/admin 使用业务权限权重，普通 VIP6 只有 600，因此不会被普通 VIP 挤到后面。
- 非 VIP、VIP 已过期、VIP API 未安装或尚未加载时，等级权重按 0 计算，继续按业务权限和名称排序。
- VIP 等级只从 MoBoxGame-VIP 缓存读取，不新增按档位权限节点。
- 头衔和 Hunter 身份字段不参与排序，不把展示字段当作业务权限。
- `player-name`：只按玩家名升序。
- `permission`：只按业务权限权重排序。
- `none`：不排序，并清理本插件创建的排序 Team。

`sort.permission-weights` 中的节点由 LuckPerms 授予即可，不要求出现在 `plugin.yml`。

排序 Team 会写入每个查看者当前使用的计分板，包括 Sidebar 的独立计分板。插件只管理 `tbtab` 与旧版 `tb[0-9a-f]{6}[0-9]{8}` 托管 Team，会自动清理 `scoreboard.dat` 中的旧版残留，不修改第三方 Objective、分数或其它 Team。玩家切换计分板后会在下一次刷新自动迁移；玩家离线、清空队列或切换 `none` 时会清理托管 Team。

## 占位符

### 内置占位符

| 占位符 | 内容 |
| --- | --- |
| `{player}` | 玩家名 |
| `{display_name}` | 玩家显示名 |
| `{title_colored}` | MoBoxGame-Title 彩色头衔；不可用时为空 |
| `{title}` | MoBoxGame-Title 无颜色头衔；不可用时为空 |
| `{title_id}` | 当前头衔 ID；不可用时为空 |
| `{title_source}` | 当前头衔来源；不可用时为空 |
| `{title_priority}` | 当前头衔优先级；不可用时为 `-` |
| `{role}` | Hunter/小游戏无颜色身份；缺失时为空 |
| `{role_colored}` | Hunter/小游戏彩色身份；缺失时为空 |
| `{role_id}` | Hunter/小游戏身份 ID；缺失时为空 |
| `{online}` | 当前服务器在线人数 |
| `{lobby_online}` | 大厅服务器在线人数；失败时回退当前服务器人数 |
| `{global_online}` | Bungee 全服在线人数；失败时回退当前服务器人数 |
| `{max_players}` | 当前服务器最大人数 |
| `{server}` | MoBoxGame-Lib 的 `server-id` |
| `{ping}` | 玩家延迟 |
| `{time}` | 当前时间 |
| `{date}` | 当前日期 |
| `{points}` | 点券 |
| `{level}` | 玩家等级 |
| `{vip}` | 当前 VIP 名称；无 VIP 时显示 `defaults.vip` |
| `{vip_expiry}` | VIP 到期时间；无 VIP 时显示 `defaults.vip_expiry` |
| `{tps}` | 最近一分钟 TPS |
| `{lp_prefix}` | LuckPerms 前缀 |
| `{lp_suffix}` | LuckPerms 后缀 |
| `{lp_group}` | LuckPerms 主组 |

颜色代码使用 `&`，例如 `&b`、`&l`、`&r`。

### 默认值与失败回退

`defaults` 中的值用于：

- 可选插件未安装
- 异步读取尚未完成
- API 读取失败
- 遇到未知占位符

```yaml
defaults:
  lobby_online: "0"
  global_online: "0"
  points: "-"
  level: "-"
  vip: "普通玩家"
  vip_expiry: "-"
  tps: "-"
  role: ""
  role_colored: ""
  role_id: ""
  title_colored: ""
  unknown: "?"
```

### PlaceholderAPI

安装 PlaceholderAPI 后，可直接在标题、底部和玩家名称中使用 `%placeholder%` 变量。

未安装 PlaceholderAPI 时，`%placeholder%` 会原样保留，插件仍可正常启动。

### 可选插件

| 占位符 | 可选插件 |
| --- | --- |
| `{title_colored}`、`{title}`、`{title_id}`、`{title_source}`、`{title_priority}` | MoBoxGame-Title |
| `{role}`、`{role_colored}`、`{role_id}` | Hunter / 后续小游戏插件 |
| `{points}` | MoBoxGame-Points |
| `{level}` | MoBoxGame-Level |
| `{vip}`、`{vip_expiry}` | MoBoxGame-VIP |
| `{lp_prefix}`、`{lp_suffix}`、`{lp_group}` | LuckPerms |
| `%placeholder%` | PlaceholderAPI |

插件已安装但 API 尚未就绪或读取失败时，会显示 `defaults` 中对应回退值。

## 命令

| 命令 | 说明 |
| --- | --- |
| `/tab` | 查看可用命令 |
| `/tab help` | 查看可用命令 |
| `/tab toggle` | 开启或关闭自己的 Tab 显示 |
| `/tab toggle <玩家>` | 管理员开启或关闭指定玩家的 Tab 显示 |
| `/tab reload` | 重载配置与消息 |
| `/tab status` | 查看刷新周期、显示人数和可选服务状态 |

`/tablist` 是 `/tab` 的别名。

个人显示开关只在本次在线期间保存，玩家重新登录后恢复 `tab.default-enabled`。

## 权限

| 权限 | 默认 | 说明 |
| --- | --- | --- |
| `moboxgame.tab.use` | 所有玩家 | 允许切换自己的 Tab 显示 |
| `moboxgame.tab.admin` | OP | 允许使用全部管理命令 |
| `moboxgame.tab.admin.reload` | OP | 允许执行 `/tab reload` |
| `moboxgame.tab.admin.status` | OP | 允许执行 `/tab status` |
| `moboxgame.tab.admin.toggle` | OP | 允许切换指定玩家的 Tab 显示 |

权限建议通过 LuckPerms 统一维护。

## 兼容性

- 支持 Spigot/Paper 1.8.8 与 Paper 26.3。
- 插件源码与 JAR 字节码目标为 Java 8；Paper 26.3 按服务端要求使用对应的 Java 运行环境。
- 首次有玩家进入后，控制台会输出 `MoBoxGame-Tab 数据包通道` 日志，写明当前服务端、标题/底部和玩家信息通道；无法适配时输出 `MoBoxGame-Tab 数据包通道降级` 警告，并安全跳过对应能力。
- 全服在线使用 BungeeCord `PlayerCount`，需要后端通过 BungeeCord 连接。
- 1.8.8 客户端兼容由 ViaVersion 处理；Paper 26.3 的旧客户端兼容由服务端与 ViaBackwards 配置决定。
- 玩家列表排序使用标准 Scoreboard Team，支持 Sidebar 独立计分板，并会清理旧版托管 Team。
- 可选安装 MoBoxGame-Title、MoBoxGame-Points、MoBoxGame-Level、MoBoxGame-VIP、LuckPerms、PlaceholderAPI。
- 不需要 MySQL，不使用 Redis。

## 常见问题

### Tab 没有显示

依次检查：

1. `MoBoxGame-Lib` 是否已安装并启用。
2. `plugins/MoBoxGame-Lib/config.yml` 中的 `server-id` 是否正确。
3. 玩家是否执行过 `/tab toggle` 关闭了显示。
4. 首次有玩家进入后，控制台是否输出 `MoBoxGame-Tab 数据包通道` 或 `MoBoxGame-Tab 数据包通道降级` 日志；1.8.8 正常应使用 1.8.8 NMS 通道，Paper 26.3 正常应显示 Paper 现代服务端以及已选用的页眉页脚、玩家信息通道。

### 页眉页脚没有显示

1. 确认服务端为支持的 Spigot/Paper 1.8.8 或 Paper 26.3，并使用包含 26.3 兼容修复的 JAR。
2. 首次有玩家进入后，查看控制台 `MoBoxGame-Tab 数据包通道` 日志。Paper 26.3 正常应显示 `Paper 现代服务端`、`Paper setPlayerListHeaderFooter API` 和 `26.3 NMS ClientboundPlayerInfoUpdatePacket`。
3. 若出现 `MoBoxGame-Tab 数据包通道降级`，按日志列出的缺失字段或 API 检查服务端构建版本并反馈日志；该情况下插件仍会继续处理占位符、玩家列表名称与原有配置。

### `{title_colored}` 为空

确认 `MoBoxGame-Title` 已安装并启用，玩家已经选择或获得当前头衔，然后执行 `/tab reload` 或等待下一次刷新。Title 缺失时该占位符回退为空字符串属于正常行为。

### `{lobby_online}` 或 `{global_online}` 不正确

确认服务器通过 BungeeCord 连接。`{global_online}` 需要代理支持标准 `PlayerCount` 插件消息；`{lobby_online}` 还要求 `placeholders.online-counts.lobby-servers` 填写 Bungee 配置中的真实服务器名称。请求失败或缓存过期时会回退当前服务器人数。

### `{points}`、`{level}` 或 `{vip}` 一直显示默认值

确认对应插件已安装并启用，且 API 已经完成初始化。执行 `/tab status` 查看接入状态。

### `%placeholder%` 没有替换

确认 PlaceholderAPI 已安装并启用，且对应变量已经注册。未安装时保留原样是正常行为。

### 玩家顺序没有变化

确认 `sort.mode` 不是 `none`。使用 `permission` 模式时，还需要确认玩家已经通过 LuckPerms 获得 `sort.permission-weights` 中配置的权限节点。

### VIP 排序没有生效

确认 `sort.mode` 为 `vip`，MoBoxGame-VIP 已安装并启用，且玩家 VIP 尚未过期。执行 `/tab status` 可以查看当前排序模式。VIP 缓存更新后，下一次 Tab 刷新会应用等级权重。
### 和其他 Tab 插件冲突

其他 Tab 插件也会修改玩家名称、玩家信息或排序 Team。请只保留一个负责 Tab 名称与排序的插件，避免互相覆盖。

### 修改配置后没有立即生效

执行：

```text
/tab reload
```

配置版本、标题、底部、名称模板、排序和可选服务设置都可以热重载。配置版本高于插件支持的版本时，本次重载会失败并保留上一份可用配置。