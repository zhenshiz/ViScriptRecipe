# ViScriptRecipe

ViScriptRecipe 是一个面向 Minecraft 1.21.1 / NeoForge 的可视化配方编辑与覆盖模组。它的目标很直接：把原本需要手写 JSON、写 KubeJS、反复重启或重载数据包的配方修改，变成可以在游戏内通过编辑器完成的可视化流程。

玩家使用教程见：https://doc.mafuyu.moe/wiki/ViScriptRecipe

## 功能总览

- 游戏内可视化编辑 `.recipe` 文件，支持创建、替换、删除配方。
- 通过 NeoForge 公开事件适配原版铁砧和酿造台，可编辑双输入、输出及铁砧费用。
- 按工作站分类展示配方类型，联动模组只有在已安装时才会出现在编辑器中。
- 支持物品输入、物品标签输入、工具动作输入、流体输入、Create 流体标签输入、概率输出、数量输出等常见配方参数。
- 左侧配方列表支持新增、删除、复制到下方，适合批量制作相似配方。
- “配方”菜单提供“仅显示未启用的配方”，默认关闭，开启后末尾显示 `√`，可跨工作站查找当前文件中的未启用条目。
- 支持通过配方 ID 导入当前世界已经加载的配方，兼容时会自动切换到对应配方类型并填充参数。
- 配方按 ID 自动新增或覆盖。「配方 → 删除规则」可组合多个条件，按规则预览匹配的配方 ID。
- `/viscript_recipe reload` 只重新读取本模组的 `.recipe` 文件并应用覆盖，不执行完整数据包 reload。
- `/viscript_recipe reload delta` 只向客户端发送实际变化的配方，并增量更新 JEI；普通重载会同步完整配方包和配方书，`reload full` 还会同步标签包。
- 提供 JEI 展示模式，可以只加载并展示 ViScriptRecipe 提供的配方，方便整合包作者检查当前配方包。
- JEI 19.27.0 及以上版本支持从配方页打开 VSR 来源文件。4 级 OP 点击编辑按钮会直接定位到配方条目。多个文件写入过同一 ID 时，可按相对路径选择，最后生效的文件会标明「当前生效」。发布整合包时，可在服务端 `config/viscript_recipe_config.toml` 的 `[recipes]` 下设置 `jei_editor_button = false`，执行 `/viscript_recipe reload` 或 `/viscript_recipe reload delta` 即可刷新。
- 提供配方模组的专用编辑 UI 与导入器，包括 Iron's Spells、Ice and Fire、Farmer's Delight、Farm & Charm、Create、Applied Energistics 2、ExtendedAE、Extended Crafting、Ars Nouveau、Kaleidoscope Cookery、Kaleidoscope Tavern、Avaritia、Fungal Infection: Spore、L_Ender's Cataclysm、Touhou Little Maid、Goety、Mystical Agriculture、Industrial Foregoing、Alloy Smelter、Mekanism、Draconic Evolution、Eidolon: Repraised、Ender IO、TACZ、Just Dire Things、Confluence: Otherworld、Lychee、OmniSequence: Transfinite 和 AE2 Lightning Tech。

## AI 编辑与扩展

编辑器已接入 VSL AI 对话，可读取实际配方类型的模板、字段说明和 Schema，创建或修改配方，并在画布中预览后应用、放弃或撤销。已安装的联动类型使用同一入口。

第三方类型可在 `RecipeEditorType.of(...).withAiSupport(new RecipeAiSupport() { ... })` 中提供字段说明、读写、Schema 和校验；原有注册代码默认自动支持持久化字段。完整契约与示例见 [VSL AI 接口文档](../ViScriptLib/docs/ai-integration.md#配方类型注册的-ai-契约)。

## 基本信息

- Minecraft：`1.21.1`
- Mod Loader：NeoForge `21+`
- Java：`21`
- 必需依赖：LDLib2
- 内置依赖：ViScriptLib 会随本模组打包
- 配方文件目录：`ldlib2/assets/viscript_recipe/recipes/*.recipe`
- 配置文件：`config/viscript_recipe_config.toml`

## 兼容模组清单

ViScriptRecipe 自带原版配方编辑器，并按模组是否安装动态注册下表中的联动类型。可选模组没有安装时，不会出现在编辑器分类、配方类型列表或导入器中；安装后无需额外开关即可启用对应支持。

### 必需与基础组件

| 组件 | Mod ID | 关系 | 说明 |
| --- | --- | --- | --- |
| Minecraft | `minecraft` | 必需 | 当前目标版本为 `1.21.1`。 |
| NeoForge | `neoforge` | 必需 | 当前开发与运行目标为 NeoForge `21.1.x`。 |
| LowDragLib2 | `ldlib2` | 必需 | 提供编辑器 UI、持久化和菜单基础设施。 |
| ViScriptLib | `viscript_lib` | 随模组提供 | ViScriptRecipe 会将 ViScriptLib 作为内置依赖打包。 |
| Just Enough Items | `jei` | 可选 | 提供 JEI 风格的工作区贴图、配方预览和增量同步目标；未安装时编辑器使用内置贴图。 |

### 配方联动模组

下表是代码中实际注册的全部可选 `RecipeCompatModules`。每个模组都包含对应的配方编辑类型；已实现导入器的模组还支持从当前世界已加载的原生配方创建编辑条目。

| 模组 | Mod ID | 编辑器/导入器 |
| --- | --- | --- |
| Iron's Spells 'n Spellbooks | `irons_spellbooks` | 支持 RecipeManager 配方 |
| Ice and Fire CE | `iceandfire` | 支持 |
| Farmer's Delight | `farmersdelight` | 支持 |
| Farm & Charm | `farm_and_charm` | 支持 |
| Create | `create` | 支持 |
| Applied Energistics 2 | `ae2` | 支持 |
| ExtendedAE | `extendedae` | 电路切片器、水晶装配器、水晶修复器；复用 JEI 分类与槽位布局 |
| AdvancedAE | `advanced_ae` | 反应仓原生配方；复用 JEI 画布 |
| OmniSequence: Transfinite（万象构序：超限） | `molecularmanipulator` | 物质构筑、研究、整机配方导入声明；NeoForge 2.0.12+ |
| Neo ECO AE Extension | `neoecoae` | 冷却、集成工作站、大型集成工作站；原生 JEI 编辑画布；21.2.14+ |
| Powah!（能源器） | `powah` | 充能合成；原生 JEI 六输入槽、产物及 FE 显示；NeoForge 6.2.10+ |
| AE2 Crystal Science（晶体科学） | `ae2cs` | 电路蚀刻、晶能聚合、粉碎；复用原生 JEI 画布；NeoForge 1.2.1 |
| AE2 Lightning Tech（闪电科技） | `ae2lt` | 7 类原生配方与 JEI 编辑画布；NeoForge 2.1.3+ |
| Draconic Evolution | `draconicevolution` | 支持 |
| Eidolon: Repraised | `eidolon_repraised` | 支持 |
| Ender IO | `enderio` | 支持 |
| Extended Crafting | `extendedcrafting` | 支持 |
| Ars Nouveau | `ars_nouveau` | 支持 |
| Kaleidoscope Cookery | `kaleidoscope_cookery` | 支持 |
| Kaleidoscope Tavern | `kaleidoscope_tavern` | 支持 |
| Re-Avaritia / Avaritia | `avaritia` | 支持 |
| Fungal Infection: Spore | `spore` | 支持 |
| L_Ender's Cataclysm | `cataclysm` | 支持 |
| Touhou Little Maid | `touhou_little_maid` | 支持 |
| Goety | `goety` | 支持 |
| TACZ（NeoForge 1.21.1 移植版） | `tacz` | 支持枪械工作台；枪械、弹药、配件和自定义物品共用原生配方类型 |
| Just Dire Things | `justdirethings` | 凝胶蔓延、方块标签蔓延、投入流体、能力升级、镐尖斧合成 |
| Lychee | `lychee` | 14 类原生配方；可视原料和产物槽、条件与动作表单 |
| Mystical Agriculture | `mysticalagriculture` | 支持 |
| Industrial Foregoing | `industrialforegoing` | 支持 |
| Alloy Smelter | `alloy_smelter` | 支持 |
| Mekanism | `mekanism` | 支持 |
| Confluence: Otherworld | `confluence` | 支持 |

这里的“支持”指本模组已经注册了对应的编辑器类别、配方数据模型和原生配方构造逻辑；“导入器”只对能够无损映射到当前编辑器数据模型的原生配方启用。某些模组的 JEI 动态展示页、Data Map 或运行时 synthetic 配方不是 `RecipeManager` 配方，因此不会被错误地列为可上传的 `.recipe` 类型。

AE2 Lightning Tech 联动在安装 AE2、闪电科技 2.1.3+ 和 Thunderbolt Core 后自动启用，覆盖 `lightning_transform`、`lightning_simulation`、`lightning_assembly`、`overload_processing`、`crystal_catalyzer`、`firmament_conversion`、`lightning_strike`。画布直接绘制原生 JEI 分类及其动画、流体槽和雷击结构预览，点击槽位进入属性栏，支持 JEI 拖入和 Shift 拖拽复制。物品与数量共用 VSL 的 `ViScriptItemStack` 配置器；候选材料、标签、能耗、闪电等级、催化模式、结构坐标与消耗开关均可编辑。普通物品产物、标签产物和方块采集产物保留原生语义；采集产物由服务端解析，并沿用原生网络序列化同步。客户端导入只能取得原模组同步的配方快照，因此原生采集产物导入后是已经解析的物品产物。仅作 JEI 说明的特斯拉线圈、生长及多方块展示页不作为可执行配方注册。

OmniSequence 联动在安装模组及其 AE2、ExtendedAE、AppliedEnhancements 等前置后自动启用。在“物质构筑井”工作站中，可编辑 `matter_fabrication`、`matter_research`、`matter_machine_import` 三类原生定义，支持导入、上传、增删改及普通/增量重载。构筑配方提供材料、可复用催化剂、产物和精确流体槽位，以及时间、AE 能耗和研究开关；AE 物品/流体资源通过属性栏编辑，数量使用 long 保存。研究可编辑前置与完成次数、解锁列表、所需模组、阶段、各深度并行数、材料倍率和独立材料费用。整机声明可编辑来源机器、序列化器、嵌套研究及物品/流体/资源路径映射。

导入时保留复杂原料、多候选条件、物品/流体组件、第三方 AE 资源和自定义 AE 键映射；复杂原料需要明确“替换原料条件”后才会改成普通原料，第三方 AE 键映射目前保留原值。原生整机导入产生的运行时配方及多方块结构展示页不作为独立定义导入。相关定义及整机声明所引用来源配方的增量重载会重建原生 JEI 页面，以更新派生配方和研究提示。

ExtendedAE 联动支持按 ID 导入、编辑和重载三种机器配方。水晶装配器可编辑 9 格物品材料和可选流体，水晶修复器可编辑修复前后的方块、燃料和成功率。物品和流体支持标签，导入时保留原有的复杂匹配条件。编辑画布复用 ExtendedAE 自带的 JEI 分类。

AdvancedAE 联动覆盖反应仓配方 `advanced_ae:reaction`。可编辑 9 格物品材料、流体材料、物品或流体产物和每次反应的 FE 消耗。导入保留材料的复杂匹配条件，编辑画布复用 AdvancedAE 自带的 JEI 反应仓分类。

联动模组及其前置直接在 `build.gradle` 中声明。

TACZ 联动使用 `tacz:gun_smith_table_crafting` 原生配方，材料支持独立数量，产物保留完整物品组件及枪包页签。画布沿用 JEI 的左侧产物、右侧材料布局，并通过 VSR 属性栏编辑。特殊 NBT 或多候选原料会保留原始条件，直到玩家明确替换。配件适用查询是 JEI 的兼容关系展示，不作为合成配方导入。TACZ 的枪包工作台过滤器和页签仍决定配方在实际工作台及 JEI 中的可见性；增量重载涉及 TACZ 时会重建 JEI 的动态分类。

Lychee 联动支持方块左右键交互、物品燃烧、方块内浸泡、铁砧合成、下落方块碾压、引雷、物品与方块爆炸、方块随机刻、滴水石锥滴落、高级有序合成、实体周期触发及展示配方（`blank`）。安装 Lychee 及其自身依赖后，对应分类会自动出现；VSR 不限制 Lychee 的版本范围。

Lychee 配方使用其原生 Codec 编译和导入，运行及 JEI 展示交由 Lychee 自身处理。原料和直接 `drop_item` 产物可在槽位中修改；分组、说明、展示选项及相关时间和费用在属性栏中编辑。“编辑条件与动作”提供匹配对象、触发条件、后置动作和高级合成动作表单，列表支持添加、删除、排序和嵌套分支；提交前调用原生 Codec 校验，取消不会改变配方。方块可按类型或标签选择并设置状态，实体类型使用搜索选择器，合成图案使用九宫格标记选择。未修改的复杂原料、位置谓词、自定义附加数据以及第三方规则完整保留；尚无表单的扩展参数只保留原值，不提供 JSON 编辑入口。

大量规则默认折叠为摘要，展开时才加载详细表单。可按显示名称、类型 ID 或参数搜索，使用“展开结果 / 收起结果”批量查看；搜索只过滤显示，清空搜索后可拖动左侧 `=` 排序。顶部操作栏可搜索新增类型、复制或删除选中的规则，复制会保留嵌套条件并插入下方。点击画布动作会直接定位对应规则，产物属性栏也提供“编辑此动作及条件”。方块、方块标签、实体及实体标签复用公共搜索补全控件。

Lychee 的 JEI 分类由原生插件根据 `group` 动态生成，左右键交互共用分类，铁砧配方使用原生铁砧展示，高级有序合成使用原版合成分类扩展。涉及 Lychee 的增量重载会刷新原生运行索引并重建 JEI，支持分组变更、`ghost` 和 `hide_in_viewer`。方块随机刻和实体周期触发沿用 Lychee 自身的展示范围，VSR 不为其额外创建 JEI 页面。

## 指令

| 指令 | 作用 |
| --- | --- |
| `/viscript_recipe editor` | 打开配方编辑器。 |
| `/viscript_recipe editor <file>` | 打开或创建指定 `.recipe` 文件，文件名支持补全。 |
| `/viscript_recipe reload` | 重新读取并应用本模组 `.recipe` 配方文件。 |
| `/viscript_recipe reload delta` | 只同步新增、修改和删除的配方，并局部更新 JEI；不刷新原版配方书和标签。 |
| `/viscript_recipe reload full` | 在普通重载基础上额外同步标签包，帮助 JEI 重建依赖标签的配方显示。 |
| `/viscript_recipe status` | 查看上一次加载的文件数、条目数、成功/跳过/失败数量。 |

编辑器可以在单人世界、局域网世界和专用服务器中打开。多人服务器上的编辑器会读取服务端配方文件和注册表数据，并可将 `.recipe` 文件直接上传到服务器的 `ldlib2/assets/viscript_recipe/recipes` 目录；使用 `/viscript_recipe reload delta`、`/viscript_recipe reload` 或 `/viscript_recipe reload full` 应用修改。

## 配方文件与删除规则

配方按 `namespace:path` 写入。ID 已存在时替换，不存在时新增。属性栏在 ID 下方显示预计结果。

在「配方 → 删除规则」中为当前文件添加规则。同一条规则的所有条件均须满足，任一启用的规则命中就会删除。每个条件均可取反。列表旁的数字是这条规则单独命中的数量，右侧可以浏览具体 ID。

| 条件 | 填写示例 | 匹配内容 |
| --- | --- | --- |
| 配方 ID 等于 | `minecraft:stick` | 完整配方 ID |
| 配方命名空间 | `create` | ID 冒号左侧的部分 |
| ID 正则包含 | `zinc\|copper` | 在完整 ID 中查找，用 `^` 和 `$` 可限定首尾 |
| 配方类型 | `minecraft:crafting_shaped` | 配方序列化器 ID，可区分有序、无序合成 |
| 物品输入 | `#minecraft:planks` | 原生配方公开的输入候选物品，接受物品 ID 或物品标签 |
| 主要产物 | `minecraft:iron_ingot` | 原生配方公开的展示产物，接受物品 ID 或物品标签 |
| 配方分组 | `planks` | 配方声明的 group 字符串 |

服务端按相对路径排序加载文件。每个文件先在当时的配方集合上匹配全部删除规则，再按列表顺序写入启用的配方。例如先按命名空间清理配方，再写回希望保留的几个 ID。预览读取服务端上次加载时该文件生效前的配方；未命名或放在配方目录外的草稿按最后一个文件预览。规则应用到文件后，沿用原有的保存、上传和重载流程。

`.recipe` 根标签的 `formatVersion` 是文件格式版本，缺少该字段时按第 1 版读取。编辑器打开文件或服务端加载配方时，会先在内存中逐版迁移，再读取配方。保存时才将升级后的格式写入文件。

第 1 版升到第 2 版时，新增与替换条目继续按 ID 写入，删除条目转为精确 ID 规则。旧文件中先写入、后删除的同 ID 条目保留内容并停用。迁移时缺少旧删除条目对应的编辑类型，会生成停用规则。

### 原版铁砧与酿造台事件配方

在工作站中选择“铁砧”或“酿造台”，可以创建 `viscript_recipe:anvil`、`viscript_recipe:brewing` 规则。规则沿用 `.recipe` 文件、配方 ID、导入、上传、普通和增量重载；服务端通过 `AnvilUpdateEvent` 和 `RegisterBrewingRecipesEvent` 执行，无需工作站 Mixin。

画布沿用 JEI 对应分类的槽位坐标和贴图：铁砧显示双输入、加号、箭头、输出和经验费用；酿造台显示顶部材料、底部三个输入槽及右上输出。三个底部槽同步编辑同一条输入条件。未安装 JEI 时使用原版贴图，布局不变。

铁砧可编辑左侧物品、右侧材料、输出物品、经验等级消耗和右侧材料消耗。费用至少为 1 级，左侧按原版逻辑消耗整组；右侧不足时不允许取出结果。重命名输入仍有效。

酿造台可编辑底部输入、顶部材料和输出，物品组件可用于限定具体药水。每个匹配的底部槽输出一件，一次酿造最多处理三个槽，共消耗一件顶部材料；时间、燃料和材料容器返还沿用原版逻辑。动态适配器读取当前世界的配方，因此重载后立即生效。

原版硬编码铁砧操作和药水组合没有 RecipeManager 配方 ID，不能按 ID 导入或删除。删除规则可移除 VSR 自己创建的事件配方，随后恢复原版处理。多条 VSR 规则匹配同一组合时，按配方 ID 字典顺序选择第一条。

## 编辑器能力

- 左侧是配方列表，可以按工作站分类查看、选择、新增、删除和复制配方。
- 中间是可视化工作区，会根据配方类型显示对应工作台、输入槽、输出槽、流体槽和箭头。
- 右侧是属性面板，用来编辑配方 ID、具体参数、数量、时间、热量、概率、能量消耗等。
- 支持直接点击槽位编辑物品或流体，也支持在属性面板中精细修改。
- 支持物品标签；Create 的流体输入支持流体标签，标签输入会在槽位中轮换预览匹配物品或流体。
- 支持 Farmer's Delight 砧板工具动作输入，例如斧头、刀具等工具能力。
- 支持配方导入：输入或搜索已加载配方 ID，若本模组兼容该类型，会自动生成可编辑条目。
- 支持复制到下方：基于当前配方克隆一个新条目，并自动生成 `_copy` 后缀 ID，适合做少量修改。

## 重载与 JEI

`/viscript_recipe reload` 会重新读取 `ldlib2/assets/viscript_recipe/recipes` 下的 `.recipe` 文件，然后把结果应用到当前 RecipeManager。它不会触发完整数据包 reload，因此不会额外重载其它模组的战利品表、标签生成器或数据包监听器。

安装 Create 时，重载会同时刷新 Create 的配方查找缓存，避免机器侧继续命中已经删除或替换前的旧配方。

`/viscript_recipe reload delta` 会比较本次与上一次由 ViScriptRecipe 管理的最终配方状态，只向在线玩家发送新增、修改和删除的配方。客户端会局部替换 RecipeManager 索引，并通过 JEI 公开运行时接口隐藏旧页面、加入新页面，不触发标准完整配方包所引发的原版配方书、搜索树和 JEI 全量重启。这个模式不会刷新原版配方书或标签，适合编辑期间频繁预览普通配方内容修改。

如果展示模式已开启、变化数量过多、配方无法安全编码，或者客户端发现配方版本不一致，增量模式会自动回退或请求一次普通完整配方同步。JEI 分类使用专用展示对象而不能安全局部替换时，只重建 JEI，不重新传输服务器全部配方。Create 自动酿造和 Iron's Spells 炼药锅属于这种专用展示类型。

普通重载会向在线玩家发送新的配方包，并同步配方书。它不会同步标签包，因此卡顿更少，适合只改配方内容的开发流程。

`/viscript_recipe reload full` 会在普通重载基础上额外发送标签包，用来帮助 JEI 感知标签相关变化并刷新界面。这个模式会比普通重载更重，通常只在新增、删除或修改标签相关输入后需要使用。

普通重载与未发生回退的增量重载使用相同的加载统计，只通过提示开头的“已重载”或“已增量重载”区分同步模式。例如：

```text
已重载 ViScriptRecipe 配方：文件 1，条目 2，启用 2，应用 2，跳过 0，失败 0，当前配方 9839。
已增量重载 ViScriptRecipe 配方：文件 1，条目 2，启用 2，应用 2，跳过 0，失败 0，当前配方 9839。
```

| 统计项 | 含义 |
| --- | --- |
| 文件 | 本次成功读取并反序列化的 `.recipe` 文件数量。 |
| 条目 | 上述文件中包含的全部配方条目数量，包括未启用的条目。 |
| 启用 | 已开启、会参与本次应用流程的条目数量。 |
| 应用 | 写入成功的配方条目数加上命中的启用删除规则数。 |
| 跳过 | 停用的条目或规则、未命中的删除规则，以及缺少编辑器类型的条目数量。 |
| 失败 | 因配方 ID、配方类型、参数或构建过程错误而应用失败的条目数量；详细原因会写入日志。 |
| 当前配方 | 应用完成后 RecipeManager 中的配方总数；通常包含原版、其它模组以及 ViScriptRecipe 管理的配方。展示模式开启时，只包含最终保留的展示配方。 |

这些字段描述的是 `.recipe` 文件的读取和应用结果，不是发送给客户端的增量变化数量。增量成功提示不再显示删除数、新增或更新数、内部配方版本以及“原版配方书未刷新”尾注，但其同步行为没有改变：`reload delta` 仍然不会刷新原版配方书或标签。增量模式触发完整同步回退时，会改为显示回退原因和当前配方总数。

配置项：

| 配置项 | 默认值 | 作用 |
| --- | --- | --- |
| `recipes.showcase_only_viscript_recipes` | `false` | 展示模式。开启后会清空基础配方，只加载 ViScriptRecipe 的 `.recipe` 配方，方便检查配方包。 |

## 支持的原版配方

| 工作站 | 支持的配方类型 |
| --- | --- |
| 工作台 | `minecraft:crafting_shaped`、`minecraft:crafting_shapeless` |
| 熔炉 | `minecraft:smelting` |
| 高炉 | `minecraft:blasting` |
| 烟熏炉 | `minecraft:smoking` |
| 营火 | `minecraft:campfire_cooking` |
| 切石机 | `minecraft:stonecutting` |
| 锻造台 | `minecraft:smithing_transform` |

原版有序、无序、切石和锻造转换配方支持解锁提示配置。烧炼类配方支持经验值和处理时间。

## 支持的联动配方

联动配方只会在对应模组已安装时注册到编辑器中。下面的类型 ID 以代码中已注册的 `RecipeEditorType` 为准，可作为 `.recipe` 条目的 `type` 对照。

### Iron's Spells 'n Spellbooks (`irons_spellbooks`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 炼药锅 | `irons_spellbooks:alchemist_cauldron_fill`、`irons_spellbooks:alchemist_cauldron_empty`、`irons_spellbooks:alchemist_cauldron_brew` |
| 锻造台 | `irons_spellbooks:smithing_transform_no_addition` |

仅支持通过 Minecraft RecipeManager 管理的配方。炼药锅可编辑物品、输入及多个输出流体、副产物、声音和容纳限制；酿造副产物遵循上游编码规则，数量固定为一件。无追加材料锻造可编辑模板、基础物品和结果，并保留原生装备数据继承规则。上述类型支持导入、保存和重载。铁魔法采用原版配方类型的配方使用现有原版编辑器，Create 联动配方使用 Create 编辑器。

奥术铁砧、卷轴回收和动态药水逻辑不提供编辑入口。炼药锅遵循铁魔法原生流体黑名单，不注入工作站 Mixin。无追加材料锻造在当前版本没有内置 JSON 配方，但可以创建或导入数据包提供的配方。

### Ice and Fire CE (`iceandfire`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 龙钢锻炉 | `iceandfire:dragonforge` |

龙钢锻炉支持火龙、冰龙、雷龙三种龙息类型，并可编辑输入、血液/材料、输出和锻造时间。

### Farmer's Delight (`farmersdelight`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 厨锅 | `farmersdelight:cooking` |
| 砧板 | `farmersdelight:cutting` |

厨锅支持多材料、容器、输出和烹饪参数。砧板支持输入材料、工具动作、多个输出、输出概率和声音设置。

### Farm & Charm / 农场与魅力 (`farm_and_charm`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 烹饪锅 | `farm_and_charm:pot_cooking` |
| 火炉 | `farm_and_charm:stove` |
| 混合碗 | `farm_and_charm:crafting_bowl` |
| 烘焙机 | `farm_and_charm:roaster` |
| 筒仓 | `farm_and_charm:drying` |
| 绞肉机 | `farm_and_charm:mincer` |

六类配方按原生机器容量提供输入槽位：烹饪锅和烘焙机 6 槽、火炉 3 槽、混合碗 4 槽、筒仓和绞肉机各 1 槽。烹饪锅和烘焙机支持容器与经验参数；烹饪锅、烘焙机和火炉支持“需要学习配方”开关；绞肉机和筒仓支持原生加工分类（MEAT、WOOD、STONE、METAL，也可填写自定义分类）。所有输入槽都支持物品或物品标签候选项，导入器会拒绝超过机器槽位容量的配方。

### Create (`create`)

| 工作站或处理方式 | 支持的配方类型 |
| --- | --- |
| 粉碎轮 | `create:crushing` |
| 石磨 | `create:milling` |
| 动力锯 | `create:cutting`、`create:block_cutting` |
| 动力冲压机 | `create:auto_packing`、`create:pressing`、`create:compacting` |
| 砂纸 | `create:sandpaper_polishing` |
| 鼓风机 | `create:blasting`、`create:smoking`、`create:splashing`、`create:haunting` |
| 注液器 | `create:filling` |
| 分液池 | `create:emptying` |
| 动力搅拌器 | `create:mixing`、`create:automatic_shapeless`、`create:automatic_brewing` |
| 机械手 | `create:deploying` |
| 手动右键应用 | `create:item_application` |
| 动力合成器 | `create:mechanical_crafting` |
| 序列组装 | `create:sequenced_assembly` |

Create 处理配方支持物品输入、流体输入、物品输出、流体输出、处理时间、热量需求和保留手持物品等参数。带流体输入的 Create 配方可以使用具体流体或流体标签，当前包括 `create:filling`、`create:mixing`、`create:compacting`、`create:automatic_brewing`，以及序列组装中的注液步骤；`create:emptying` 的流体是输出，仍使用具体流体。动力搅拌、动力压缩和自动无序配方支持在单个物品槽中设置数量，保存时会展开为多个 Create `Ingredient`。每个 `RecipeEntry` 编译并注册一个配方 ID；配方内的多个产物属于同一个配方。序列组装支持部署、冲压、切削和注液步骤。

### Applied Energistics 2 / 应用能源2 (`ae2`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 压印器 | `ae2:inscriber` |
| 充能器 | `ae2:charger` |
| 物品转化 | `ae2:transform` |
| 熵变机械臂 | `ae2:entropy` |

压印器支持上方/下方压印模板（可选）、中间原料，以及“消耗上下方原料”开关（关闭时压印后保留模板）。充能器支持以转动次数或 AE 能量描述的充能需求。物品转化覆盖爆炸转化和浸入流体两种方式，原料按每页 9 槽分页编辑，并支持可选原料候选。熵变机械臂支持升温/降温模式、匹配输入方块/流体、设置输出方块/流体、额外掉落，以及方块状态的单值、多值和范围匹配；输出方块设为 `minecraft:air` 可移除方块。

### Mekanism / 通用机械 (`mekanism`)

| 工作站或处理方式 | 支持的配方类型 |
| --- | --- |
| 物品处理 | `mekanism:crushing`、`mekanism:enriching`、`mekanism:smelting`、`mekanism:combining`、`mekanism:sawing` |
| 化学品处理 | `mekanism:chemical_infusing`、`mekanism:activating`、`mekanism:centrifuging`、`mekanism:chemical_conversion`、`mekanism:oxidizing`、`mekanism:pigment_extracting`、`mekanism:pigment_mixing` |
| 流体和化学品处理 | `mekanism:separating`、`mekanism:washing`、`mekanism:evaporating`、`mekanism:condensentrating`、`mekanism:decondensentrating` |
| 物品 + 化学品机器 | `mekanism:crystallizing`、`mekanism:dissolution`、`mekanism:compressing`、`mekanism:purifying`、`mekanism:injecting`、`mekanism:nucleosynthesizing`、`mekanism:metallurgic_infusing`、`mekanism:painting` |
| 其他 | `mekanism:energy_conversion`、`mekanism:reaction` |

通用机械的工作区采用与 JEI 相同的“输入 → 箭头 → 输出”阅读方向；物品输入继续使用现有物品/物品标签编辑和 Shift+左键拖拽复制。流体、流体标签、化学品、化学品标签均使用注册表搜索补全；化学品候选显示本地化名称，ID 仍可作为搜索词。各类型会按原生 Codec 显示数量、每刻消耗、时长、能量和概率等实际参数；旋转式冷凝机的冷凝与反冷凝方向分别对应 `mekanism:condensentrating` 和 `mekanism:decondensentrating`。

导入器当前无损支持单一化学品与化学品标签。Mekanism 的复合、差集、交集化学品原料表达式不会被静默降级：导入时会明确拒绝，需手动重建或等待专用 UI 支持。JEI 中的营养液化器、锅炉和 SPS 是动态展示分类，不是普通 `RecipeManager` 配方，因此不会被伪装成可上传的配方条目。

### Mystical Agriculture / 神秘农业 (`mysticalagriculture`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 注魔祭坛 | `mysticalagriculture:infusion` |
| 觉醒祭坛 | `mysticalagriculture:awakening` |
| 附魔器 | `mysticalagriculture:enchanter` |
| 种子再处理器 | `mysticalagriculture:reprocessor` |
| 灵魂提取器 | `mysticalagriculture:soul_extraction` |
| 灵魂刷怪笼 | `mysticalagriculture:soulium_spawner` |

注魔祭坛支持中心输入、基座材料、结果和组件转移；觉醒祭坛额外支持四个觉醒精华槽。附魔器支持带数量的材料与附魔 ID 自动补全，其附魔书结果由附魔参数派生。种子再处理器支持输入和结果。灵魂提取器支持生物灵魂类型自动补全与灵魂数量，其灵魂罐为只读派生预览。灵魂刷怪笼支持带数量的输入，以及包含实体 ID 和权重的实体列表；实体 ID 可自动补全，JEI 槽位中的刷怪蛋同样是派生预览。

上述六类均提供专用 JEI 风格工作区和已加载配方导入。神秘农业 JEI 中的 Crux/生长基座信息页来自作物注册表，不是由 Recipe Codec 和 RecipeManager 管理的配方，因此不会作为可编辑配方类型注册。

### Industrial Foregoing / 工业先锋 (`industrialforegoing`)

| 工作站或处理方式 | 支持的配方类型 |
| --- | --- |
| 材料石工作厂粉碎 | `industrialforegoing:crusher` |
| 溶解室 | `industrialforegoing:dissolution_chamber` |
| 流体提取机 | `industrialforegoing:fluid_extractor` |
| 激光钻矿物 | `industrialforegoing:laser_drill_ore` |
| 激光钻流体 | `industrialforegoing:laser_drill_fluid` |
| 材料石工作厂生成 | `industrialforegoing:stonework_generate` |

粉碎配方支持输入与输出 Ingredient。溶解室支持最多八个物品输入、流体或流体标签输入、处理时间，以及可分别启用的物品和流体输出。流体提取机支持输入、输出方块及方块状态、破坏概率、输出流体和默认配方标记。激光钻矿物与流体配方支持催化剂、输出数量或流体量、实体 ID/实体标签条件，以及深度、权重、群系和维度黑白名单。材料石工作厂生成配方支持输出，以及水和岩浆的需求量与消耗量。

这六类均提供对应 JEI 布局的可视化工作区和已加载配方导入。流体参数支持具体流体或流体标签；方块、实体、实体标签、群系标签和维度条件均使用自动补全。导入器只接受原生 Codec 能无损表达的单一流体或流体标签原料，遇到其它自定义流体原料类型时会明确拒绝，而不会静默替换数据。

### Alloy Smelter / 合金冶炼炉 (`alloy_smelter`)

开发依赖使用 Alloy Smelter `1.2.1`（Minecraft `1.21.1` NeoForge）。该模组只有一个原生 `RecipeManager` 配方类型：

| 工作站 | 支持的配方类型 |
| --- | --- |
| 合金冶炼炉 | `alloy_smelter:smelting` |

JEI 会按照配方的 `requiredTier` 将同一配方类型分成一级、二级和三级三个分类；这不是三个不同的配方 Codec。编辑器保留 JEI 中最多五个有序材料槽、输出 `ItemStack`、材料独立数量、熔炼时间 `smeltingTime`、每 tick 燃料消耗 `fuelPerTick` 和所需熔炉等级 `requiredTier`。输入数量使用 Alloy Smelter 的 `Material.count` 字段保存，不会错误地把数量写进 Ingredient 的物品栈。

Alloy Smelter 的配方由原生 Serializer 构造，导入器只接受实际的 `SmeltingRecipe`，不会把 JEI 分类或多方块等级标签伪装成额外配方类型。

### Confluence: Otherworld / 汇流来世 (`confluence`)

编辑器覆盖汇流来世 JEI 中由 `RecipeManager` 管理的十五类配方：微光嬗变、天磨、祭坛、地狱熔炉、重型工作台、炼药桌、制箭台、烹饪锅、锯木机、固化机、困难模式砧、困难模式熔炉、织布机、染缸和水晶球。每类都使用汇流来世的官方中文工作站名称和对应 JEI 布局，并提供已加载配方导入。

数量原料会在独立槽位属性中保存原料和数量；重型工作台、锯木机、困难模式砧与织布机分别保留有序/无序模式，固化机保留原生有序模式并支持 4×4 以内的图案尺寸。天磨、重型工作台和水晶球支持 Codec 实际提供的生物群系、附近方块/流体、搜索半径、状态谓词和墓地条件；烹饪锅的容器、热源方块、状态属性和方块实体 SNBT 也可点击单独编辑。微光嬗变支持多结果列表、输入数量和官方游戏阶段枚举补全。

提炼机、叶绿提炼机、泰拉药剂展示和盔甲套装奖励来自 Data Map 或运行时 JEI synthetic 分类，不是普通 `RecipeManager` 配方，因此不会伪装成可上传的 `.recipe` 类型。

### Extended Crafting (`extendedcrafting`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 合成核心 | `extendedcrafting:combination` |
| 合成台 | `extendedcrafting:shaped_table`、`extendedcrafting:shapeless_table`、`extendedcrafting:ultimate_singularity` |
| 量子压缩机 | `extendedcrafting:compressor_recipe` |
| 末影合成器 | `extendedcrafting:shaped_ender_crafter`、`extendedcrafting:shapeless_ender_crafter` |
| 通量合成器 | `extendedcrafting:shaped_flux_crafter`、`extendedcrafting:shapeless_flux_crafter` |

Extended Crafting 合成台在编辑器里统一为一个工作台，通过配方数据中的层级和尺寸字段选择 `3x3`、`5x5`、`7x7`、`9x9`。旧的基础、高级、精英、终极类型 ID 会被兼容归一到当前合成台类型。

### Ars Nouveau (`ars_nouveau`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 附魔装置 | `ars_nouveau:enchanting_apparatus`、`ars_nouveau:armor_upgrade`、`ars_nouveau:enchantment` |
| 灌注室 | `ars_nouveau:imbuement` |
| 抄写台 | `ars_nouveau:glyph` |
| 粉碎 | `ars_nouveau:crush` |

附魔装置支持试剂、基座物品、魔源消耗和结果；灌注室支持输入、基座物品、魔源和结果；抄写台支持法术输入与经验消耗；粉碎支持多输出、概率和最大数量。

### Kaleidoscope Cookery (`kaleidoscope_cookery`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 炒锅 | `kaleidoscope_cookery:pot` |
| 汤锅 | `kaleidoscope_cookery:stockpot` |
| 石磨 | `kaleidoscope_cookery:millstone` |
| 砧板 | `kaleidoscope_cookery:chopping_board` |
| 蒸笼 | `kaleidoscope_cookery:steamer` |
| 茶壶 | `kaleidoscope_cookery:teapot` |

森罗物语配方支持各工作站专属参数，例如汤底、容器、翻炒次数、蒸制时间、茶汤流体、气泡颜色和模型 ID。

### Kaleidoscope Tavern / 森罗物语：酒馆 (`kaleidoscope_tavern`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 酒桶 | `kaleidoscope_tavern:barrel` |
| 果盆 | `kaleidoscope_tavern:pressing_tub` |
| 雪克杯 | `kaleidoscope_tavern:shaker` |

酒桶支持最多 4 个材料（可空）、流体输入、容器和酿造单位时间；果盆支持材料、流体输入和单次压榨产量（默认 125 mB），输出为对应的流体桶；雪克杯支持最多 3 个材料，饮品颜色由酒馆模组在运行时推导，不在配方中保存。三类配方均提供 JEI 风格工作区和已加载配方导入。

### Avaritia / Re-Avaritia (`avaritia`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 合成台 | `avaritia:shaped_table`、`avaritia:shapeless_table`、`avaritia:no_consume_catalyst_shaped`、`avaritia:infinity_catalyst`、`avaritia:eternal_singularity`、`avaritia:full_matter_cluster` |
| 中子压缩机 | `avaritia:compressor` |
| 终极锻造台 | `avaritia:extreme_smithing` |

Avaritia 合成台在编辑器里统一为一个工作台，通过配方数据中的层级和尺寸字段选择幽匿、下界、末地、终极合成台规格。旧的幽匿、下界、末地、终极类型 ID 会被兼容归一到当前合成台类型。无限催化剂、永恒奇点和完整物质团是模组自带的特殊无序合成类型，编辑器允许修改材料和固定结果数量；无限催化剂与完整物质团还支持配方分组。

### L_Ender's Cataclysm / 灾变 (`cataclysm`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 机械融合铁砧 | `cataclysm:weapon_fusion` |
| 紫水晶祭坛 | `cataclysm:amethyst_bless` |

机械融合铁砧支持基础装备、融合材料和结果；紫水晶祭坛支持祭品、祝福时间和结果。两类配方均提供专用工作区与导入器。

### Fungal Infection: Spore / 真菌感染：孢子 (`spore`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 孢子手术台 | `spore:surgery`、`spore:grafting` |

手术配方提供 `4x4` 的 16 个材料槽；嫁接配方提供 3 个材料槽。两者都使用孢子手术台专用编辑 UI，并支持结果编辑和从已加载配方导入。

### Touhou Little Maid / 车万女仆 (`touhou_little_maid`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 祭坛 | `touhou_little_maid:altar_recipe` |

东方女仆祭坛支持材料、灵力消耗、结果、显示翻译键和输出实体类型。输出实体使用自动补全选择；普通物品输出使用 `minecraft:item`，也可选择女仆、闪电等祭坛原生支持的实体类型。

### Ender IO (`enderio`)

基于 Minecraft 1.21.1 的 Ender IO `8.2.12-beta`，支持以下十类原生配方的创建、导入、编辑和覆盖：

| 配方 | 编辑内容 |
| --- | --- |
| 火焰合成 | 基底方块/方块标签、允许维度、燃烧后方块、多产物概率和掉落数量范围 |
| 合金冶炼 | 最多三个带数量的原料、产物、能量、经验和单原料熔炼模式 |
| SAG 磨粉 | 原料、最多四个物品/标签产物、概率、可选产物和研磨球加成模式 |
| 切片拼接 | 六个固定位置的原料、产物和能量；斧与剪刀显示为机器工具 |
| 灵魂绑定 | 原料、产物、能量、经验等级、实体/生物分类/灵魂数据集条件和组件复制 |
| 储罐 | 物品输入输出、带数量的流体或流体标签、灌入/倒出模式 |
| 发酵槽 | 两个试剂标签、输入输出流体和发酵时间 |
| 天气变更 | 消耗流体和目标天气 |
| 附魔器 | 原料及数量、附魔 ID、费用倍率和等级预览 |
| 灵魂实体有序合成 | 合成网格、产物、配方书分组；保留原生灵魂传递行为 |

导入会保留多候选原料、特殊灵魂/组件原料和复合流体条件。特殊条件以只读预览显示，选择“替换为普通原料”才会清除。附魔器的 JEI 页面按附魔等级生成，修改时会完整重建 JEI 以刷新全部等级。

JEI 的灵魂引擎页面读取 `eio_soul/engine` 实体燃料数据，并非 `RecipeManager` 配方，本次不将其注册为配方编辑类型。涂装机在该版本未注册 JEI 配方分类。上游原版工作台/熔炉配方继续使用 VSR 的原版编辑器。

版本由根目录 `gradle.properties` 的 `ender_io_version` 统一管理；依赖声明位于 VSR 的 `build.gradle`。Ender Core 仅作为编译依赖，运行时由 Ender IO 自带的内嵌 JAR 提供。

### Eidolon: Repraised (`eidolon_repraised`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 坩埚 | `eidolon_repraised:crucible` |
| 灵工台 | `eidolon_repraised:worktable`、`eidolon_repraised:dye` |
| 火盆仪式 | `eidolon_repraised:ritual_brazier`、`eidolon_repraised:ritual_brazier_crafting`、`eidolon_repraised:ritual_brazier_summoning`、`eidolon_repraised:ritual_brazier_location`、`eidolon_repraised:ritual_brazier_command` |

覆盖原生 JEI 的坩埚、灵工台、火盆仪式三个分类，以及原版合成分类中的特殊染色配方。坩埚按步骤编辑材料和搅拌次数，支持纯搅拌步骤及步骤排序；灵工台提供可调尺寸的中心图案和上、右、下、左四个试剂槽。特殊染色使用原生配方类，保留输入物品的组件继承和染料颜色计算行为。

火盆仪式可编辑试剂、基座材料、聚焦材料、生命消耗，以及原生行为 ID、合成结果、召唤实体及数量、结构标签或有序命令列表。通用仪式还提供不消耗的固定材料槽；物品合成仪式支持继承试剂组件；物品和命令仪式支持粒子符号与 ARGB 颜色。材料候选项、标签、部分组件匹配和严格组件匹配均可在槽位属性面板中编辑。

所有八种类型都支持已加载原生配方导入。由于原生 JEI 将五种仪式合并到一个分类，修改这些配方时通过 JEI 配方更新事件重建分类，避免增量重载后留下旧配方。唱咒等没有接入上述 JEI 分类的类型不在本次编辑器范围内。

### Draconic Evolution / 龙之进化 (`draconicevolution`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 聚合合成核心 | `draconicevolution:fusion_crafting` |

聚合合成使用龙之进化 JEI 的核心、产物和两侧注入材料布局，支持核心材料、物品或标签候选项、所需堆叠数量、结果及其组件、四级科技等级、64 位总能量消耗，以及每个注入材料的消耗开关。可以调整材料槽数；超过 32 槽时分页编辑，其他页面的材料会保留。空槽不会编译进原生配方。没有 JEI 时使用内置槽位背景。

导入器使用原生 `FusionRecipe`，保留所有候选项、标签、`StackIngredient` 数量和消耗标记。为避免改变自定义配方的行为，带自定义匹配/执行逻辑的 `IFusionRecipe` 实现和无法精确表达的自定义 Ingredient 会拒绝导入。核心按所需数量消耗；注入器遵循龙之进化原生逻辑，即满足所需堆叠数量，但开启消耗时只消耗 1 个。

龙岩箱在 JEI 中使用原版工作台合成与熔炼类别，可通过已有原版编辑器编辑对应配方。龙之进化是可选联动；开发环境依赖的版本集中在主工程 `gradle.properties`，其必需前置 Brandon's Core 和 CodeChickenLib 由 `ViScriptRecipe/build.gradle` 配置。

### Goety / 诡厄巫法 (`goety`)

| 工作站 | 支持的配方类型 |
| --- | --- |
| 诅咒注入器 | `goety:cursed_infuser_recipes` |
| 黑暗祭坛 | `goety:ritual` |
| 死灵火盆 | `goety:brazier` |
| 瓦解聚晶 | `goety:pulverize` |
| 女巫坩埚 | `goety:brewing` |

黑暗祭坛支持激活物、基座材料、灵魂消耗、仪式行为、召唤、献祭、转化、定位结构、附魔和研究等可选条件。女巫坩埚支持药水效果自动补全，并可选择不限制实体、实体标签或单个实体；后两种模式会显示相应的自动补全输入框。定位结构在界面中显示熟悉的结构 ID，但保存时会映射为 Goety Codec 所需的结构标签。

## 导入已加载配方

编辑器支持输入配方 ID 导入当前世界已经加载的配方。导入时会按已注册的导入器判断配方是否兼容；兼容时自动生成对应类型的 `RecipeEntry`，不兼容时会显示错误提示。

当前导入器覆盖原版配方，以及已安装联动模组中的 Iron's Spells、Ice and Fire、Farmer's Delight、Farm & Charm、Create、Applied Energistics 2、Extended Crafting、Ars Nouveau、Kaleidoscope Cookery、Kaleidoscope Tavern、Avaritia、Fungal Infection: Spore、L_Ender's Cataclysm、Touhou Little Maid、Goety、Mystical Agriculture、Industrial Foregoing、Alloy Smelter、Mekanism、Draconic Evolution、Eidolon: Repraised、Ender IO 和 Confluence: Otherworld 的上述已实现类型。导入优先使用对应模组的专用导入器，而不是按 JSON 字段猜测配方结构。

部分复杂自定义材料表达可能无法导入，例如导入器暂不认识的自定义 Ingredient 或 FluidIngredient。遇到这种情况时，仍然可以手动在编辑器中重新创建配方。

## 注意事项

- 配方编辑器主要面向整合包作者和服务器管理员；多人服务器中只有具备 `/viscript_recipe` 指令权限的玩家可以打开编辑器。
- 联动模组没有安装时，对应工作站和配方类型不会出现在编辑器中。
- `.recipe` 文件是本模组自己的配方覆盖文件，不是原版 JSON 数据包文件。
- 展示模式 `recipes.showcase_only_viscript_recipes` 会清空基础配方后再应用 `.recipe`，更适合调试和展示，不建议在不了解效果时直接用于正式整合包。
- 如果只改配方内容并主要通过 JEI 检查，优先使用 `/viscript_recipe reload delta`；需要同步原版配方书时使用 `/viscript_recipe reload`；新增、删除或修改标签后使用 `/viscript_recipe reload full`。

## 开发与构建

ViScriptRecipe 现在作为 [ViScriptLib](https://github.com/zhenshiz/ViScriptLib) 多项目工程的一个子模块开发。**本仓库的代码无法单独构建和启动**：构建脚本依赖主工程统一提供的插件、依赖版本与运行配置，编译期也依赖同工程中的 ViScriptLib 子项目。

请通过主工程获取完整代码：

```bash
# 克隆主工程并同时拉取全部子模块
git clone --recursive https://github.com/zhenshiz/ViScriptLib.git
cd ViScriptLib

# 已克隆过主工程时，可手动拉取/更新子模块
git submodule update --init --recursive
```

常用命令（均在主工程根目录执行）：

| 命令 | 作用 |
| --- | --- |
| `./gradlew :ViScriptRecipe:build` | 单独构建本模组 |
| `./gradlew :ViScriptRecipe:runClient` | 启动客户端调试本模组 |
| `./gradlew buildAll` | 构建所有子项目，产物在主工程根目录 `build/libs` |
| `./gradlew cleanLibs` | 清理所有子项目的构建产物 |

对本仓库的修改需要以子模块的形式提交并推送到本仓库；随后在主工程中再提交一次指向新 commit 的子模块引用。

## 开发者文档

后续新增模组配方联动时，应沿用现有的数据模型、类型注册、原生配方工厂、导入器、槽位聚焦属性面板和 JEI 双贴图适配结构；兼容模组清单以 `src/main/java/com/viscript_recipe/IModModule.java` 的 `@LDLRegister` 模块注册和 `src/main/resources/META-INF/neoforge.mods.toml` 中的实际注册为准。

### Just Dire Things (`justdirethings`)

基于 NeoForge 1.21.1 的 **1.5.7**（CurseForge 文件 `7463040`）。提供五类原生配方的创建、导入、持久化、可视化编辑及重载：

| 编辑类型 / 原生序列化器 | 编辑内容 |
| --- | --- |
| `justdirethings:goospread` | 输入/产物方块及完整状态、最低凝胶等级、转化时间 |
| `justdirethings:goospread_tag` | 输入方块标签、产物方块状态、最低凝胶等级、转化时间 |
| `justdirethings:fluiddrop` | 输入流体源方块、催化物品、产物方块或流体及状态 |
| `justdirethings:ability` | 模板、基础工具、升级材料；原生逻辑动态生成升级后的工具 |
| `justdirethings:paxel` | 镐、斧、锹和产物，保留原生能力继承与附魔合并逻辑 |

能力升级和镐尖斧合成在编辑器中各自显示为独立工作站，归属模组为 `justdirethings`，可以通过模组 ID 或名称搜索。它们在游戏中仍使用原版锻造台和 `minecraft:smithing` 配方类型，分别保留模组的 `justdirethings:ability` 与 `justdirethings:paxel` 序列化器及特殊合成逻辑。已保存的条目无需迁移。

画布按 JEI 的槽位关系居中展示，点击槽位使用 VSR 属性栏编辑，不重复显示工作台标题。流体以流体槽预览，保存的仍是原始方块状态；标签预览不会被保存成其中一个物品。复合原料保留完整 Codec 条件，只有明确替换时才丢弃原条件。

凝胶/流体类别的 JEI UID 与原生 RecipeType 不同，并直接存储配方对象，重载时会重建 JEI；两类锻造配方继续使用原生锻造类别。普通工作台和熔炼配方沿用已有原版编辑器。JEI 的“矿物方块→资源”是模组硬编码的掉落说明，未注册原生配方序列化器，因此不作为配方导入；改变这种掉落需要修改战利品表。

重载会让凝胶和流体查询缓存失效，已放置凝胶会重新匹配产物与时间；正在进行的凝胶转化会重新计时。移除配方也会清除先前命中或未命中的缓存。

晶体科学兼容直接复用原生 JEI 分类的背景、动画与槽位位置，支持物品/标签、VSL 数量编辑、配方导入与 JEI 增量同步。复合材料与产物组件在导入和保存时保留；水晶生长展示不属于数据包配方，熵变反应室沿用 AE2 配方入口。

Neo ECO 兼容复用原生 JEI 配方绘制、动画、流体槽和参数显示，提供 9／12 格物品输入、流体输入与物品／流体输出编辑。物品数量使用 VSL 配置器，原生标签、复合材料和组件保留；大型工作站借用的其他模组配方仍通过其来源分类编辑。应用修改后由原生缓存和 JEI 重建流程更新派生配方。

Powah 兼容复用原生充能 JEI 画布和 FE 显示，支持六格材料、VSL 产物编辑、64 位能量、标签与复合材料保留，以及原生配方导入、保存和 JEI 同步。每个输入槽消耗一件材料；燃料、冷却剂和热源页面来自 Powah 配置与数据映射，不作为配方编辑类型。
