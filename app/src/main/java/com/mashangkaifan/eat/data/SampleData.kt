package com.mashangkaifan.eat.data

import com.mashangkaifan.eat.R

internal fun initialState() = AppUiState(
    recipes = sampleRecipes,
    orders = listOf(Order("ORD-1001", listOf(CartItem("r3", 1), CartItem("r4", 1)), "12月10日 18:32", "已完成")),
    plans = listOf(
        MealPlanEntry("2026-12-11", "午餐", "r1"),
        MealPlanEntry("2026-12-11", "晚餐", "r5"),
    ),
    fridge = listOf(
        FridgeItem("food-1", "鸡蛋", "12 枚", 5),
        FridgeItem("food-2", "番茄", "4 个", 2),
        FridgeItem("food-3", "小白菜", "300 克", 1),
        FridgeItem("food-4", "鲜牛奶", "950 毫升", 4),
    ),
    messages = listOf(
        MessageItem("msg-1", "晚餐拼饭已就绪", "妈妈已确认今晚的菜单，记得 18:30 回家吃饭。", "10:24", true, "协作"),
        MessageItem("msg-2", "冰箱临期提醒", "小白菜预计还有 1 天新鲜期，今天做成蒜蓉小白菜吧。", "09:10", true, "提醒"),
        MessageItem("msg-3", "订单已完成", "昨天的鲜汤鱼蛋粉订单已完成，欢迎再次点菜。", "昨天", false, "订单"),
    ),
    posts = listOf(
        FoodPost("post-1", "15 分钟搞定元气晚餐", "阿桃的小厨房", R.drawable.recipe_tomato, 128, "快手菜"),
        FoodPost("post-2", "周末在家包一顿小笼包", "南方食客", R.drawable.recipe_dumpling, 96, "一起下厨"),
    ),
)

private val sampleRecipes = listOf(
    Recipe("r1", "番茄炒蛋", "酸甜软嫩，最熟悉的家常味道", "热菜", R.drawable.recipe_tomato, 12, 4.9, "简单", listOf("快手", "下饭"), listOf("番茄 2 个", "鸡蛋 3 枚", "葱花 适量", "盐 适量"), listOf("鸡蛋打散，番茄切滚刀块。", "热油滑熟鸡蛋后盛出。", "番茄炒出汁，回锅鸡蛋并调味。")),
    Recipe("r2", "鲜汤小笼包", "薄皮多汁，周末一起慢慢包", "主食", R.drawable.recipe_dumpling, 35, 4.8, "进阶", listOf("手工", "团圆"), listOf("小笼包 8 只", "姜丝 适量", "香醋 适量"), listOf("水开后放入蒸笼。", "大火蒸 8 分钟，关火焖 2 分钟。", "搭配姜丝香醋趁热享用。")),
    Recipe("r3", "鲜汤鱼蛋粉", "汤鲜粉滑，忙碌日子的热乎一碗", "主食", R.drawable.recipe_noodles, 15, 4.7, "简单", listOf("快手", "面食"), listOf("细面 100 克", "小葱 3 根", "生抽 2 勺"), listOf("小葱切段，小火熬至焦香。", "面条煮熟后过凉水。", "拌入葱油和生抽即可。")),
    Recipe("r4", "彩虹蔬菜沙拉", "清脆爽口，把今天的新鲜装进碗里", "凉菜", R.drawable.recipe_salad, 10, 4.6, "简单", listOf("轻食", "素食"), listOf("生菜 100 克", "小番茄 6 个", "玉米粒 50 克", "油醋汁 适量"), listOf("蔬菜洗净并充分沥干。", "切成适口大小装入碗中。", "食用前拌入油醋汁。")),
    Recipe("r5", "暖胃豚骨拉面", "浓汤、溏心蛋与劲道面条", "汤", R.drawable.recipe_ramen, 30, 4.9, "进阶", listOf("暖胃", "汤面"), listOf("拉面 1 份", "豚骨汤 500 毫升", "溏心蛋 1 枚", "叉烧 2 片"), listOf("豚骨汤加热至微沸。", "拉面按包装时间煮熟。", "装碗并摆上叉烧和溏心蛋。")),
    Recipe("r6", "周末团圆饭", "一桌丰富家常菜，适合全家分享", "热菜", R.drawable.recipe_spread, 45, 5.0, "进阶", listOf("家庭", "多人餐"), listOf("当季时蔬", "鲜肉", "米饭"), listOf("提前规划菜品与下厨顺序。", "先处理耗时菜品，再准备快炒。", "趁热上桌，与家人一起开动。")),
)
