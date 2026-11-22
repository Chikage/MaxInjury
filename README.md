# Max Injury

Android 和 iOS 共用同一份 Java 玩法与界面代码。游戏使用 libGDX 1.14.2 绘制原版 3D 模型，JBox2D 2.2.1.1 在侧视平面上计算木偶、机关和碰撞。所有关卡、模型、贴图、粒子配置及音效随包提供，可离线游玩。

| | Android | iOS |
| --- | --- | --- |
| 应用名称 | Max Injury | Max Injury |
| 应用标识 | `icu.ringona.maxinjury` | `icu.ringona.maxinjury` |
| 系统版本 | 最低 API 30，目标 API 36 | 最低 iOS 17.0 |
| 安装包架构 | `arm64-v8a` | iPhone 真机 `arm64` |
| 版本 | 1.1.0，构建 3 | 1.1.0，构建 3 |

已构建的设备包可直接取用。[Android 测试签名 APK](dist/Max-Injury-1.1.0-Android-arm64.apk) · [iOS 开发签名 IPA](dist/Max-Injury-1.1.0-iOS-arm64.ipa)

## 构建与运行

使用工程自带的 Gradle Wrapper。本工程以 JDK 21 验证。Android 需要 Android SDK Platform 36，可在 `local.properties` 配置 `sdk.dir`。iOS 使用 macOS、Xcode 与 MobiVM 3.0.1。真机安装包需要本机钥匙串中的签名证书及能签署上述应用标识的描述文件。

```sh
./gradlew :core:test :ios:test
./gradlew :android:assembleDebug
./gradlew :android:lintDebug :android:assembleRelease
./gradlew :ios:createIPA
```

Android 本地测试包位于 `android/build/outputs/apk/debug/android-debug.apk`。Release 任务生成供自行签名的 APK。iOS 设备包位于 `ios/build/robovm-build/robovm/MaxInjury.ipa`。iPhone 模拟器使用独立的 arm64 模拟器构建，设备 IPA 用于已获相应签名授权的 iPhone。

## 试玩

横屏点 **Play**。首次使用支持加速度计的手机时，用平常的握姿点 **Set** 校准中立位置。进入 **Tutorial → Tutorial-1 Swipes → Start**，从木偶身上向左上方快速划过。持续按住拖动可拉拽木偶。碰撞取得伤害分，过旗并停稳后结算。**Options** 与暂停菜单都能重新校准。

**4 Swipes Collector** 开局可点一次拳套，观察木偶从平台滚上楼梯。**32 Tunnel Run** 从零次滑动开始，拾取背包后可拖动右下摇杆在管道内飞行。**Level Editor** 支持放置、拖动、旋转、保存及试玩自建关卡。最高分、自建关卡、静音和校准设置保存在应用本地。Android 使用旧版相同的偏好文件与键。

## 共享代码与原版对照

- `core/src/main/java/icu/ringona/maxinjury/` 负责场景、操作、画面、音频、物理、编辑器与计分。两端都从同一个游戏循环以固定 1/60 秒步长推进物理、燃料、引信和道具计时。
- `android/` 与 `ios/` 负责系统启动、签名配置和传感器接入。Android 优先使用加速度计，设备缺少加速度计时回退到重力传感器。iOS 从 Core Motion 获取包含重力的加速度。两端按传感器的单调时间戳与当前横屏方向送入共享滤波。20 Hz 时每次保留上次读数的 90%，死区为 0.15，上限为 ±π/4。游戏世界的重力取自关卡，59 个内置关均为 −8 场景单位/秒²。
- 15 段肢体通过 14 个关节相连。相机从 +X 方向观察，物理坐标为 (−Z, Y)。划距换算至 320 单位高的视口。沿手势取 10 个采样点向 3D 肢体投射视线，保留首次命中的肢体和表面位置。出手取释放前最近三个重采样位置中的位移，短划按距离平方增长，长划在 120 逻辑单位封顶。普通投掷先消除每段肢体逆着手势方向的速度分量，再用原版基准冲量的 0.8 倍作用于躯干中心、0.1 倍作用于所中肢体的触点、0.2 倍作用于躯干的同一投影位置。偏离重心的触点会自然产生旋转。
- 倾斜控制会随下落速度、当前横向速度调整，失重效果仅作用于木偶。楼梯、井壁、道具和机关使用同一个运动平面。求解器在固定步内处理接触，并额外检查肢体在前后姿态间扫过的拾取物，防止穿过薄触发区。
- 普通关的滑动奖励为伤害分乘以剩余次数占初始次数的比例，截去小数。启用自动机关的 Fun 关使用每次剩余滑动 5,000 分。红色道具单独储存一次强力投掷，普通次数用完时仍可使用，结算时也不会多扣一次。共享实现区分轻重碰撞与不同肢体。JBox2D 到原求解器冲量单位的换算用教程样本校准。

开发时用原版 `MaxInjury2_v1.1.1_os32.ipa` 比对手感，同时从中补齐了旧 Android 工程缺少的 22 段音效。以下命令可直接核对关卡重力、初始滑动数、模式、奖牌门槛、镜头、摆放矩阵、木偶尺寸、楼梯碰撞和全部 WAV 的原始字节。

```sh
python3 tools/verify_reference.py /path/to/MaxInjury2_v1.1.1_os32.ipa
```

对照覆盖 7 个教程、42 个挑战、10 个趣味关和 2,585 个物件。素材包括 44 个网格、50 张游戏 PNG 和 35 段原包 WAV。两份安装包均已逐字节核对全部 137 份共享资源。

## 手感与计分验证

**固定输入回放**从首关木偶的躯干中心向左上方投掷，逻辑位移为 (−163.6, −70.4)，倾斜为零。共享物理得到 4,725 伤害分、4,252 滑动奖励、8,977 总分，与原版留存的结算记录一致。35 项自动化测试覆盖不同刷新率、触点和力矩、薄道具的连续检测、管道和炸弹井、倾斜换向、叠加失重、摇杆及机关触发时机。

**倾斜对照**使用原版 1.1.1 的校准页，向模拟加速度计输入 0、0.08、0.15、0.25、0.45、0.55、0.70 和 0.85g，并复测反向输入。在 ±0.45g 附近，原版从中线向相应一侧填充约八成，约 0.53g 显示满格。两端共用这一显示刻度。控制木偶的死区、滤波与力的计算独立于指示条，iOS 的 Core Motion 接口另有左右横屏方向与时间戳测试。[原版向左倾斜](dist/verification/original-tilt-left.jpg) · [迁移版向左倾斜](dist/verification/android-tilt-left.jpg)

**实际触屏投掷**使用系统触摸事件从首关一直玩到结算。原版 IPA 在兼容环境中运行。原版和 Android 使用同一台 1080 × 540 横屏虚拟设备，以 115 毫秒向左上滑动 276 × 119 像素。iOS 26.5 使用模拟器触屏自动化，从躯干附近向左上投掷。记录中三端均用掉一次滑动，按 9/10 结算奖励。

| 运行环境和触点 | 伤害分 | 剩余滑动奖励 | 总分 | 结算截图 |
| --- | ---: | ---: | ---: | --- |
| 原版 IPA，起点 (496, 272) | 4,765 | 4,288 | 9,053 | [原版](dist/verification/original-left.jpg) |
| 原版 IPA，重复起点 (496, 272) | 3,963 | 3,566 | 7,529 | [原版复测](dist/verification/original-left-repeat.jpg) |
| Android API 33，起点 (496, 272) | 5,926 | 5,333 | 11,259 | [Android](dist/verification/android-left.jpg) |
| 原版 IPA，起点 (520, 272) | 8,513 | 7,661 | 16,174 | [原版](dist/verification/original-inner.jpg) |
| Android API 33，起点 (520, 272) | 5,650 | 5,085 | 10,735 | [Android](dist/verification/android-inner.jpg) |
| 原版 IPA，起点 (540, 272) | 1,923 | 1,730 | 3,653 | [原版](dist/verification/original-center.jpg) |
| Android API 33，起点 (540, 272) | 7,936 | 7,142 | 15,078 | [Android](dist/verification/android-center.jpg) |
| iOS 26.5 模拟器，躯干附近 | 8,492 | 7,642 | 16,134 | [iOS](dist/verification/ios.jpg) |

**机关实测**在挑战第 4 关只点一次拳套，两个平台均保留 2/2 次投掷，录得伤害分 19,326、奖励 19,326、总分 38,652。挑战第 32 关在零次投掷下拾取背包，两端摇杆均能移动木偶并消耗燃料。[Android 拳套结算](dist/verification/android-glove.jpg) · [iOS 拳套结算](dist/verification/ios-glove.jpg)

原版重复同一组触摸坐标时也出现了不同的结算分数。迁移版根据原版截图设置双臂自然下垂的起始姿势，JBox2D 在侧视平面上解算关节与碰撞。实时投掷的翻滚、落点和伤害分仍有明显差异。为贴合指尖掠过木偶边缘的操作，精确视线未命中时会再尝试 32 个逻辑单位的触摸容差。原版与迁移版的首关边缘测试均覆盖起点 x=450 命中、x=400 未命中的情况。火焰接触频率按原版约 34 Hz 估计，玻璃碎片的表现也作了简化。本次验证覆盖模拟输入与模拟器运行，尚未在两台实体手机上并排比较握持与投掷手感。
