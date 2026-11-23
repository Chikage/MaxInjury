package icu.ringona.maxinjury;

/** Display names only: catalog identifiers also key scores, mechanics and saved placements. */
final class GameText {
    private GameText() {}

    static final String MY_LEVEL = "我的关卡";

    static String modeName(String mode) {
        switch (mode) {
            case "tutorial": return "新手教程";
            case "challenge": return "挑战模式";
            case "fun": return "趣味模式";
            case "custom": return "自定义关卡";
            default: return mode;
        }
    }

    static String levelName(GameData.Level level) {
        if (level.mode.equals("custom")) return level.name;
        switch (level.name) {
            case "Tutorial-1 Swipes": return "教程 1 · 滑动投掷";
            case "Tutorial-2 More Swipes": return "教程 2 · 再次投掷";
            case "Tutorial-3 Ground": return "教程 3 · 地面碰撞";
            case "Tutorial-4 Tilt": return "教程 4 · 倾斜控制";
            case "Tutorial-5 Pickups": return "教程 5 · 拾取道具";
            case "Tutorial-6 Weapons": return "教程 6 · 使用机关";
            case "Tutorial-7 Bombs": return "教程 7 · 炸弹";
            case "1 A Gentle Intro": return "1 · 轻松入门";
            case "2 Sharp Shooter": return "2 · 神射手";
            case "3 Precision Launch": return "3 · 精准发射";
            case "4 Swipes Collector": return "4 · 收集滑动次数";
            case "5 Test Flight": return "5 · 试飞";
            case "6 Fire Starter": return "6 · 点火";
            case "7 Haymaker": return "7 · 重拳出击";
            case "8 Electric Barriers": return "8 · 电力屏障";
            case "9 Urban Hazard": return "9 · 都市险境";
            case "10 Spin and Swipe": return "10 · 旋转投掷";
            case "11 Jetpack Training": return "11 · 喷气背包训练";
            case "12 Rooftop Crime": return "12 · 屋顶疑案";
            case "13 Flying Headbutt": return "13 · 飞身头槌";
            case "14 Explosive Skiing": return "14 · 爆炸滑雪";
            case "15 Hot on the Trail": return "15 · 紧追不舍";
            case "16 Pinball": return "16 · 弹珠台";
            case "17 Rolling Bombs": return "17 · 滚动炸弹";
            case "18 Catch the Flight": return "18 · 赶上航班";
            case "19 Modern Art": return "19 · 现代艺术";
            case "20 Uppercut": return "20 · 上勾拳";
            case "21 Stairs Kill": return "21 · 致命楼梯";
            case "22 Driven by Fire": return "22 · 烈火推进";
            case "23 Bomb Shaft Descent": return "23 · 深入炸弹井";
            case "24 Back Somersault": return "24 · 后空翻";
            case "25 Unstable Situation": return "25 · 摇摇欲坠";
            case "26 Contraption": return "26 · 连环机关";
            case "27 Explosive Pinball": return "27 · 爆炸弹珠台";
            case "28 Glass Ceiling": return "28 · 玻璃天花板";
            case "29 Jetpack Relay": return "29 · 喷气背包接力";
            case "30 Hurt Locker": return "30 · 拆弹危机";
            case "31 Bombs'r'Us": return "31 · 炸弹大本营";
            case "32 Tunnel Run": return "32 · 穿越隧道";
            case "33 Cliff Mayhem": return "33 · 峭壁大乱斗";
            case "34 Bomb Shaft Ascent": return "34 · 飞出炸弹井";
            case "35 Jetpack Circuit": return "35 · 喷气背包环线";
            case "36 Bad Stock Day": return "36 · 股市暴跌";
            case "37 Jetpack Bomb Squad": return "37 · 喷气拆弹队";
            case "38 Bomb Diving": return "38 · 纵身入雷阵";
            case "39 Jetpack Course": return "39 · 喷气背包航线";
            case "40 Zero Gravity Helmet": return "40 · 失重头盔";
            case "41 Jetpack Obstacle": return "41 · 喷气背包障碍赛";
            case "42 Shattering Pinball": return "42 · 碎裂弹珠台";
            case "1 Keeps on Falling": return "1 · 坠落不止";
            case "2 Shotgun Factory": return "2 · 霰弹枪工厂";
            case "3 Bomb Dive": return "3 · 炸弹跳水";
            case "4 Flame Alley": return "4 · 火焰小巷";
            case "5 Descending Impact": return "5 · 坠落冲击";
            case "6 Playground": return "6 · 游乐场";
            case "7 Electricity": return "7 · 电力十足";
            case "8 Speeding Bullet": return "8 · 飞驰的子弹";
            case "9 Great Height": return "9 · 万丈高空";
            case "10 Max Launch": return "10 · 发射麦克斯";
            default: return level.name;
        }
    }

    static String propName(String kind) {
        switch (kind) {
            case "background": return "背景";
            case "ground": return "地面";
            case "ragdoll_max": return "麦克斯";
            case "goal": return "终点旗";
            case "wallA": return "矮墙";
            case "wallB": return "中墙";
            case "wallC": return "高墙";
            case "floorA": return "短平台";
            case "floorB": return "中平台";
            case "floorC": return "长平台";
            case "glass": return "玻璃屏障";
            case "swipe": return "滑动次数道具";
            case "swipepower": return "强力投掷道具";
            case "glove": return "拳套";
            case "bomb": return "滚动炸弹";
            case "bombred": return "固定炸弹";
            case "shotgun": return "霰弹枪";
            case "spinPanel": return "旋转挡板";
            case "stairsA": return "短楼梯";
            case "stairsB": return "中楼梯";
            case "stairsC": return "长楼梯";
            case "stairsBm": return "反向中楼梯";
            case "prop_box_0": return "小箱子";
            case "prop_box_1": return "高箱子";
            case "prop_box_2": return "大箱子";
            case "jetpack": return "喷气背包";
            case "flamethrower": return "喷火器";
            case "electricFlat": return "平板电击器";
            case "electricRound": return "球形电击器";
            case "zerogravity": return "失重道具";
            default: return kind;
        }
    }
}
