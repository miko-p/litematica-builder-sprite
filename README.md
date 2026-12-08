# Litematica Builder Sprite (Fabric 26.3)

生存向 Minecraft 26.3 建筑小精灵模组：基于原版悦灵（`Allay`）接管 AI，支持从绑定箱子（含双箱合并、木桶、潜影盒与箱内嵌套潜影盒）批量取料，并在 **4.5 格手长限制**内协助玩家完成 **Litematica** 蓝图施工。

## 核心特性

- **单 JAR 双端兼容（`environment: "*"`）**：服务端不注册任何自定义实体/物品/方块，**未装本模组的原版客户端可直接进服**，并正常看见小精灵飞行、手持方块与施工动作。
- **Litematica 软依赖隔离**：客户端无 Litematica 时安全降级；安装 Litematica `0.29.2+` 时可同步当前选中的投影，并支持切层跟建。
- **纯生存契约与容器绑定**：
  - 每位玩家最多契约 **1 只**建筑小精灵，施工期间免疫伤害。
  - 潜行 + 手持**紫水晶碎片**右键原版悦灵即可契约或解契（解契时自动把随身缓存材料依次退回玩家背包 / 绑定箱子 / 原地掉落）。
  - 普通右键已契约的小精灵可直接打开 **5 格随身背包**（每格 1 组），手动存取建材；小精灵去箱子补货时也会尽量将 5 格装满整组。
  - **潜行 + 空手右键**小精灵（或在 `P` 键控制面板点击「原地停留 / 取消停留」、使用 `/sprite stay` 与 `/sprite follow`）可像宠物一样让它原地悬停待命或恢复跟随施工。
  - 客户端渲染层在已契约小精灵头顶绘制黄色工程帽，丝滑同步头部转动且无服务端实体开销。
  - 潜行 + 手持**紫水晶碎片**右键箱子 / 木桶 / 潜影盒即可绑定或解绑材料库（支持读取箱内嵌套潜影盒）。
- **安全与边界规则**：
  - 保守安全模式：仅替换空气与可替换方块，绝不破坏玩家已有建筑。
  - 绝不凭空造水：`waterlogged=true` 方块仅在目标格已有水源时保留含水态。
  - 特殊方块扣料：双层半砖扣 2 个（已有单半砖补扣 1 个）、门/床成对校验两格扣 1 个、蜡烛/雪片/海泡菜按层数扣料。
  - 分层防卡死脱困：优先 3D 绕障与上浮，超时后短距离粒子闪烁至合法空气悬停点（绝不超 64 格）。

## 按键与指令

### 客户端快捷键与指令（`/bsprite`）
- `P`（或 `/bsprite menu`，可在按键设置中改键）：打开一站式图形控制面板（集成投影同步、施工控制与精灵管理）
- `B`（或 `/bsprite sync`）：同步当前在 Litematica 中选中的投影
- `N`（或 `/bsprite autosync [on|off]`）：切换自动跟层同步（防抖 1.5 秒）
- `V`（或 `/bsprite pause`）：暂停 / 恢复施工
- `/bsprite clear`：清空待建队列
- `/bsprite recall`：召回小精灵到身边

### 服务端指令（`/sprite`）
- `/sprite summon`：召唤并契约建筑小精灵（默认需 OP，可在 `config/builder_sprite.json` 中将 `allowSurvivalSummonCommand` 设为 `true`）
- `/sprite dismiss`：解散小精灵并归还随身缓存材料
- `/sprite recall` / `/sprite pause` / `/sprite resume` / `/sprite clear` / `/sprite status`
- `/sprite bind` / `/sprite unbind` / `/sprite unbind all` / `/sprite chests`
- `/sprite test3x3 [block]`：下发 3×3×3 纯服务端测试任务（无需 Litematica 即可验证取料与建造闭环）
- `/sprite reload`：重载配置文件（OP）

## 构建

```powershell
.\gradlew.bat test
.\gradlew.bat build
```

产物位于 `build/libs/litematica_builder_sprite-1.0.0.jar`。

## 免责声明与致谢 / Disclaimer & Credits

- 本模组为面向 **Litematica** 的第三方**非官方附属模组（Unofficial Add-on）**，与 Litematica / MaLiLib 原作者 `masa` 及社区维护者 `Sakura-Ryoko` 无任何官方从属、合作或背书关系。
- 本项目在构建与发布产物中**不包含、不修改亦不重新分发**任何 Litematica 或 MaLiLib 的源码及资源文件，仅在玩家客户端已安装 Litematica 时通过其公开接口读取投影信息。
- 感谢优秀的前置与生态项目：
  - [Litematica (Modrinth)](https://modrinth.com/mod/litematica)
  - [MaLiLib (Modrinth)](https://modrinth.com/mod/malilib)

