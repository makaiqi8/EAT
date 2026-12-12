# 素材来源与资产说明

## 1. 生成式图标

火锅、日历、冰箱、菜篮、骰子和饭团厨师为本任务生成的独立资产。1024×1024 PNG 原图保存在 `artwork/generated/`，应用使用 `app/src/main/res/drawable-nodpi/jelly_*.webp` 的 512×512 派生版本。完整提示词见 `docs/UI_PROMPTS.md`。

这些资产仅作为品牌装饰，不包含文字、真实用户头像或第三方商标。接入前仍需按目标平台政策做最终人工审查。

## 2. 菜品照片

原始下载保存在 `artwork/photos/`，应用使用压缩 WebP。以下为本次工具实际返回的来源；未把搜索摘要中未确认的摄影师姓名写入署名。

| 资源 | 来源页面 | 图片地址/说明 |
|---|---|---|
| recipe_tomato | Pexels《Delicious Chinese Tomato and Egg Stir Fry》https://www.pexels.com/photo/delicious-chinese-tomato-and-egg-stir-fry-29529570/ | https://images.pexels.com/photos/29529570/pexels-photo-29529570/free-photo-of-delicious-chinese-tomato-and-egg-stir-fry.jpeg |
| recipe_dumpling | DiasporaDays《Chinese Diaspora in NYC》中的 Soup Dumplings 图 https://diasporadays.com/communities/chinese-nyc.html | https://images.unsplash.com/photo-1529692236671-f1f6cf9683ba |
| recipe_noodles | DiasporaDays《Chinese Diaspora in NYC》中的鱼蛋汤粉图 https://diasporadays.com/communities/chinese-nyc.html | https://images.unsplash.com/photo-1555126634-323283e090fa |
| recipe_salad | Unsplash 来源的食物照片，经 Vivoo 文章检索到 https://www.vivoo.io/blogs/nutrition/balance-urine-ph | https://images.unsplash.com/photo-1437750769465-301382cdf094 |
| recipe_ramen | Unsplash Thailand Food 检索结果 https://unsplash.com/s/photos/thailand-food | https://images.unsplash.com/photo-1569562211093-4ed0d0758f12 |
| recipe_spread | Unsplash Thailand Food 检索结果 https://unsplash.com/s/photos/thailand-food | https://images.unsplash.com/photo-1722995690313-9ef561d30143 |

Pexels 与 Unsplash 各自适用其当前素材许可。正式商业发布前应再次核对许可、保留必要来源记录，并确认画面与菜名一致；不要把来源页中的“免费”理解成公共领域。

## 3. 参考图边界

用户提供的 UI 参考和业务截图只用于分析布局、材质、信息架构与功能，不直接作为应用页面或商品图片分发。应用中的瓷片、状态和组件均由 Compose 实现。
