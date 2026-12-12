# 马上开饭 3D 果冻瓷片 Implementation Plan

> **For agentic workers:** 本会话内按任务顺序执行；不启用子代理，不自动提交 Git。

**Goal:** 创建可运行、可测试的安卓原生高保真应用，完成五个主 Tab 与选菜、计划、冰箱等关键交互。

**Architecture:** 单 Activity + Compose，ViewModel 暴露单一 `StateFlow<AppUiState>`，本地 `AppRepository` 统一修改数据。生产迁移路线为 Room SSOT + Retrofit + WorkManager，详见 `docs/ARCHITECTURE.md`。

**Tech Stack:** Kotlin、Jetpack Compose、Material 3、Navigation 3、Lifecycle、Coil、JUnit、Compose UI Test。

## Global Constraints

- applicationId 固定为 `com.mashangkaifan.eat`。
- minSdk 26，Java/Kotlin 目标 17；版本只在 Version Catalog 管理。
- 不把演示数据、生成资产或模拟提交描述为真实后端能力。
- 所有点击目标至少 48 dp，正文支持长中文和字体缩放。
- 原 WSL 工程保持不变，只修改当前工作区 `EAT` 副本。

---

### Task 1: 工程与状态模型

**Files:**
- Create: `settings.gradle.kts`、`build.gradle.kts`、`gradle/libs.versions.toml`
- Create: `app/build.gradle.kts`、`app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/mashangkaifan/eat/data/Models.kt`
- Create: `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- Test: `app/src/test/java/com/mashangkaifan/eat/data/AppRepositoryTest.kt`

**Interfaces:**
- Produces: `data class AppUiState(...)`、`class AppRepository` 及其 `addToCart(recipeId)`、`updateCart(recipeId, delta)`、`submitOrder()`、`addMeal(recipeId, slot)`、`addFridgeItem(name, amount)`。
- `submitOrder()` 把当前菜篮快照转为订单并清空菜篮；空菜篮返回 `false`，不得生成空订单。

- [ ] 先写菜篮累计、空订单拒绝、计划添加、冰箱添加/消耗的失败测试。
- [ ] 运行 `:app:testDebugUnitTest`，确认测试因实现缺失失败。
- [ ] 创建不可变模型和仓库最小实现，使用 `MutableStateFlow` 私有写入、`StateFlow` 公开读取。
- [ ] 再运行 `:app:testDebugUnitTest`，要求全部通过。

### Task 2: 设计系统与资产

**Files:**
- Create: `app/src/main/java/com/mashangkaifan/eat/ui/theme/Theme.kt`
- Create: `app/src/main/java/com/mashangkaifan/eat/ui/components/Jelly.kt`
- Create: `app/src/main/java/com/mashangkaifan/eat/ui/components/RecipeCard.kt`
- Create: `app/src/main/res/drawable-nodpi/*.png`、`app/src/main/res/drawable/*.xml`
- Create: `docs/UI_PROMPTS.md`、`docs/ASSET_SOURCES.md`

**Interfaces:**
- `JellyTile(modifier, colors, onClick?, content)` 提供统一形状和反馈。
- `RecipeCard(recipe, quantity, onAdd, onClick)` 只接收状态和事件，不访问仓库。

- [ ] 记录每个 3D 资产的生成 Prompt、透明背景、用途与负面约束。
- [ ] 下载并记录真实食品照片来源，转换为适合包体的 WebP。
- [ ] 创建色板、字号、圆角、渐变、描边和阴影 token。
- [ ] 用 Preview 检查长文本、图标缺失 fallback 和 48 dp 点击区域。

### Task 3: 五个主目的地与导航

**Files:**
- Create: `MainActivity.kt`、`EatApplication.kt`
- Create: `ui/AppViewModel.kt`、`ui/EatApp.kt`、`ui/navigation/Destinations.kt`
- Create: `feature/home/HomeScreen.kt`、`feature/orders/OrdersScreen.kt`
- Create: `feature/discover/DiscoverScreen.kt`、`feature/messages/MessagesScreen.kt`
- Create: `feature/profile/ProfileScreen.kt`
- Test: `app/src/androidTest/java/com/mashangkaifan/eat/MainFlowTest.kt`

**Interfaces:**
- `EatApp(viewModel)` 观察 `AppUiState` 并向无状态页面下发事件。
- 五个顶级目的地保留各自返回状态，二级页面显示系统返回按钮。

- [ ] 先写五个 Tab 标签存在及可切换的 UI 测试。
- [ ] 创建 Navigation 3 返回栈和 `NavDisplay`，接入底部导航。
- [ ] 实现五个页面的加载、内容、空状态和必要 Snackbar。
- [ ] 运行 UI 测试，验证首页/订单/发现/消息/我的切换。

### Task 4: 关键业务流程

**Files:**
- Create: `feature/recipe/RecipeDetailScreen.kt`、`feature/recipe/AddRecipeScreen.kt`
- Create: `feature/cart/CartScreen.kt`、`feature/plan/MealPlanScreen.kt`
- Create: `feature/fridge/FridgeScreen.kt`、`feature/settings/ThemeScreen.kt`

**Interfaces:**
- 详情与列表调用同一 `addToCart`；订单、计划和冰箱只通过 ViewModel 修改状态。
- 添加菜谱名称为空白时显示错误，合法输入创建本地 Recipe 并返回首页可见。

- [ ] 编写“加两道相同菜→数量为 2→提交→订单出现→菜篮清空”的仓库测试。
- [ ] 编写添加菜谱空名称校验测试。
- [ ] 实现详情、添加、菜篮、计划、冰箱、主题页面。
- [ ] 编写并运行“菜谱→加菜→菜篮→提交订单”Compose 主流程测试。

### Task 5: 架构文档、验证与交付

**Files:**
- Create: `docs/ARCHITECTURE.md`、`README.md`
- Modify: 仅在验证暴露问题的源文件。

- [ ] 用官方 Android 架构、Navigation 3 和 Now in Android 资料复核设计。
- [ ] 记录数据流、模块边界、实体关系、同步冲突、错误处理、安全、测试与分阶段落地。
- [ ] 运行环境检查；只有 required build checks 为 ready 才构建。
- [ ] 执行单元测试、`:app:assembleDebug`，记录真实输出与 APK 路径。
- [ ] 有兼容设备时验证实际 UI 和主流程；无设备则明确未执行项，不声称视觉验证通过。
