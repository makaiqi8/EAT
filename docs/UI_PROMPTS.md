# 《马上开饭》生成式 UI 资产提示词

## 1. 使用规范

- 只生成独立器物、食物或吉祥物，不生成包含文字的完整页面。
- 生成参数：`1024x1024`、PNG、transparent background、三分之四视角、主体居中、四周至少 8% 安全区。
- 接入安卓前保留原图，派生为 512×512 WebP；UI 文字、按钮、列表和状态一律用 Compose 实现。
- 通用负面约束：`text, letters, numbers, logo, watermark, brand, people, hands, cluttered background, hard rectangular edges, flat vector style, pixelation, extra objects, cropped subject, excessive bloom, plastic-looking harsh reflections`。
- 负面约束只用于减少误差，不代表每次都能完全避免；仍需人工检查透明通道、主体完整性、色彩与可读性。

## 2. 已生成并接入的 6 项资产

### 2.1 火锅主视觉 — `jelly_hotpot.webp`

```text
A single adorable round Chinese hotpot bowl with two wooden chopsticks and tiny steam curls, premium 3D jelly glass toy, translucent coral peach and creamy vanilla resin, subsurface scattering, thick rounded forms, glossy edge highlights, soft internal glow, studio softbox lighting, three-quarter view, centered isolated object, no text, no letters, no logo, no people, transparent background.
```

### 2.2 饮食计划 — `jelly_calendar.webp`

```text
A single cute desk calendar with rounded pages and one check mark symbol, premium 3D jelly glass toy, translucent sky blue lavender and pearly white resin, subsurface scattering, thick soft edges, glossy highlights, gentle internal glow, studio lighting, three-quarter view, centered isolated object, no text, no numbers, no letters, no logo, transparent background.
```

### 2.3 厨房冰箱 — `jelly_fridge.webp`

```text
A single cute compact refrigerator with rounded doors and a tiny green vegetable peeking out, premium 3D jelly glass toy, translucent mint green aqua and milky white resin, subsurface scattering, thick soft edges, glossy highlights, gentle internal glow, studio lighting, three-quarter view, centered isolated object, no text, no letters, no logo, transparent background.
```

### 2.4 菜篮 — `jelly_basket.webp`

```text
A single cute shopping basket filled with a milk bottle leafy greens and an orange, premium 3D jelly glass toy, translucent honey yellow apricot and pearly white resin, subsurface scattering, thick soft edges, glossy highlights, gentle internal glow, studio lighting, three-quarter view, centered isolated object, no text, no letters, no logo, transparent background.
```

### 2.5 随机选菜 — `jelly_dice.webp`

```text
A single playful pair of dice with soft peas carrot cubes and a tiny sparkle, random meal concept, premium 3D jelly glass toy, translucent tangerine coral and creamy vanilla resin, subsurface scattering, thick soft edges, glossy highlights, gentle internal glow, studio lighting, three-quarter view, centered isolated object, no text, no numbers, no letters, no logo, transparent background.
```

### 2.6 饭团厨师 — `jelly_chef.webp`

```text
A single adorable smiling rice ball chef wearing a small chef hat and holding a wooden spoon, premium 3D jelly glass toy, translucent milky white peach and mint resin, subsurface scattering, thick soft edges, glossy highlights, gentle internal glow, studio lighting, three-quarter view, centered isolated character, no text, no letters, no logo, transparent background.
```

## 3. 后续完整资产矩阵的统一基底

以下每条都与 `BASE` 拼接后独立生成，保持同一材质语言：

```text
BASE = A single centered isolated object, premium 3D jelly glass toy, translucent resin with subsurface scattering, thick rounded forms, soft internal color diffusion, glossy white edge highlights, gentle contact shadow, high-end studio softbox lighting, three-quarter view, full subject visible, transparent background, no text, no letters, no numbers, no logo, no watermark.
```


### 3.1 发现灵感 — `jelly_inspiration.webp`

```text
BASE + a tiny open recipe book with a glowing tangerine star and three soft sparkles rising from the pages, coral peach, lavender and creamy vanilla palette, magical but restrained, no readable writing on pages.
```

### 3.2 空菜篮 — `jelly_empty_basket.webp`

```text
BASE + an empty rounded shopping basket tilted slightly forward with one tiny sleepy green pea beside it, honey yellow and milky white palette, friendly empty-state mood, not sad, no face on the basket.
```

### 3.3 空冰箱 — `jelly_empty_fridge.webp`

```text
BASE + a small open refrigerator with visibly empty rounded shelves and one gentle mint sparkle, mint aqua and pearly white palette, clean fresh empty-state mood, no food and no hidden objects.
```

### 3.4 空饮食计划 — `jelly_empty_plan.webp`

```text
BASE + a blank rounded desk calendar with a tiny spoon and fork resting diagonally on the page, sky blue and lavender palette, blank page without symbols or writing, inviting and calm.
```

### 3.5 消息中心 — `jelly_message.webp`

```text
BASE + two overlapping soft chat bubbles with a small coral heart floating between them, grape purple, sky blue and pearly white palette, no punctuation or text inside bubbles.
```

### 3.6 厨房成员 — `jelly_members.webp`

```text
BASE + three distinct rounded rice ball characters standing together, one with a mint scarf, one with a peach scarf and one with a tiny chef hat, joyful family teamwork, simple facial dots only.
```

### 3.7 克隆厨房 — `jelly_clone_kitchen.webp`

```text
BASE + two miniature rounded kitchen houses connected by a short translucent curved arrow, one coral and one lavender, clearly duplicated shapes, no arrow text and no extra buildings.
```

### 3.8 厨房日记 — `jelly_diary.webp`

```text
BASE + a small open blank notebook with a rounded pencil and a tiny heart-shaped steam curl, sky blue, coral peach and creamy vanilla palette, blank pages without lines or writing.
```

### 3.9 下单成功 — `jelly_order_success.webp`

```text
BASE + a rounded takeout food bag with a large translucent mint check symbol hovering above it and two restrained confetti pieces, mint green and creamy vanilla palette, celebratory success state.
```

### 3.10 通用错误 — `jelly_error.webp`

```text
BASE + a slightly tilted rounded soup bowl with one tiny cracked egg beside it and a soft coral warning glow, muted coral and creamy vanilla palette, friendly recoverable-error mood, no frightening expression.
```

### 3.11 菜谱默认封面 — `jelly_recipe_placeholder.webp`

```text
BASE + a simple rounded dinner plate with a mint leaf, a small coral tomato and a creamy rice mound arranged neatly, appetizing editorial food icon, generous empty space, no cutlery text or branding.
```

## 4. 人工验收清单

1. 透明通道真实存在，边缘没有黑色或白色底。
2. 主体完整，筷子、把手、蒸汽等细节不被裁切。
3. 在 48–96 dp 显示时仍能一眼识别，不靠微小文字。
4. 同一屏的高光方向、饱和度、透明度和投影一致。
5. 不用生成式人物头像冒充真实用户；厨师只作为品牌吉祥物。
6. 资产不可用时回退到 Material 图标，不影响按钮功能。
