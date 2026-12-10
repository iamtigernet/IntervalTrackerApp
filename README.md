# IntervalTracker（定时提醒与今日轨迹记录 App）

一个基于 **Kotlin + Jetpack Compose + Room + ForegroundService + OpenStreetMap (osmdroid)** 的安卓应用。

## 核心功能
1. **自定义时间间隔提醒**：支持预设（5 / 15 / 30 / 60 分钟）或自定义分钟数。运行后台服务后，按设定间隔发送本地通知提醒。
2. **提醒时自动记录当前位置**：每次定时提醒触发时，自动通过 `FusedLocationProviderClient` 获取当前经纬度与精度，并存入本地 Room 数据库（也支持点击“立即记录”手动打卡）。
3. **今日轨迹地图主页**：打开 App 即显示全屏地图，自动加载**今天（00:00 至当前）**的所有记录点，按时间顺序绘制轨迹折线（Polyline）与时间点标记（Marker），点击标记可查看具体记录时间与坐标。
4. **免 API Key 开箱即用**：地图使用 OpenStreetMap（`osmdroid`），无需申请 Google Maps API Key 即可直接编译运行。

## 编译与运行步骤
1. 使用 **Android Studio**（推荐 Koala / Ladybug 或更新版本）选择 **Open**，打开本 `IntervalTrackerApp` 目录。
2. 等待 Gradle 自动同步依赖（首次同步需要网络连接以拉取 Maven 依赖与 Gradle 8.7）。
3. 连接 Android 真机（Android 8.0 / API 26 及以上）或启动带定位模拟的模拟器，点击 **Run**。
4. 首次打开请授予 **定位权限** 与 **通知权限**。

## 注意事项
- 在部分国产定制系统（MIUI、HyperOS、ColorOS、HarmonyOS 等）上，如需长时间息屏后台运行，建议在系统设置中将本应用设为“无限制”省电策略并允许后台定位。

## 云端远程编译 APK（GitHub Actions，无需本地安装 Android Studio）
项目已内置 `.github/workflows/build-apk.yml`：
1. 在 GitHub 新建一个仓库，将本文件夹内所有文件（含隐藏文件夹 `.github`）上传/推送到仓库的 `main` 或 `master` 分支。
2. 打开仓库顶部的 **Actions** 标签页，等待 `Build Android Debug APK` 运行完成（约 2–3 分钟）。
3. 点击该次运行记录底部的 **Artifacts -> IntervalTracker-debug-apk** 即可下载 `app-debug.apk` 安装到手机。
