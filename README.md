<img width="1272" height="2772" alt="Screenshot_2026-12-02-16-34-51-38_9e11575c2752fdd6ff175bc28ae50335" src="https://github.com/user-attachments/assets/efa4e353-5699-4995-af7e-3080488a8ce9" /># Wallhaven for Android

一个第三方的 [Wallhaven]安卓客户端，用 Kotlin + Jetpack Compose 从零构建。

原生体验、无广告、无内购，支持瀑布流浏览、标签检索、本地收藏与下载管理。

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Compose-BOM%202024.12.01-green.svg)](https://developer.android.com/jetpack/compose)
[![minSdk](https://img.shields.io/badge/minSdk-24-orange.svg)]()
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

## 功能

**浏览**
- 瀑布流 / 等高网格双布局，一键切换
- 最新、热门、排行榜、随机、少标签五种栏目
- 无限滚动 / 分页两种加载模式
- 筛选：纯度、分类、分辨率、比例、颜色、排序

**检索**
- 关键词搜索 + 搜索历史
- 标签库，5 种排序、分类筛选、标签搜索历史
- 按作者查看作品

**详情**
- 左右滑动切换相邻壁纸
- 双击放大 / 单击隐藏 UI（纯净看图）
- 设为壁纸、收藏、下载、分享

**本地**
- 收藏 / 浏览记录 / 已下载三个列表，各自独立的布局、排序、拖动锁定
- 下载管理：实时进度、速度、剩余时间
- 下载后自动写入系统相册
- 口令分享：`#WH<id>#`

**其他**
- 屏蔽词过滤（关键词 / 标签 / 作者）
- 图片缓存上限可调（默认 5GB，LRU 淘汰）
- 配置导入导出（`.json`）
- 深色 / 浅色 / 跟随系统
- 镜像源与官方源切换
- 检查更新

## 截图

| 浏览 | 详情 | 收藏 |
|:---:|:---:|:---:|
| ![浏览]<img width="636" height="1386" alt="Screenshot_2026-12-02-16-33-54-87_9e11575c2752fdd6ff175bc28ae50335" src="https://github.com/user-attachments/assets/243f1379-e175-4b08-9770-6b55af9d2cae" /> | 
 | ![详情]<img width="636" height="1386" alt="Screenshot_2026-12-02-16-35-51-51_9e11575c2752fdd6ff175bc28ae50335" src="https://github.com/user-attachments/assets/78c5397e-7e74-44d9-b855-cccbc437f8cf" /> | 
 | ![收藏]<img width="636" height="1386" alt="Screenshot_2026-12-02-16-34-51-38_9e11575c2752fdd6ff175bc28ae50335" src="https://github.com/user-attachments/assets/4be17949-ae26-49ea-be1a-a43b9ea88b69" /> | 
 |


## 运行环境

| 项 | 要求 |
|---|---|
| 最低系统 | Android 7.0（API 24） |
| 目标系统 | Android 15（API 35） |
| 构建 JDK | **JDK 17**（AGP 8.7 不支持 JDK 21+） |
| Android SDK | compileSdk 35、build-tools 35.0.0 |
| Gradle | 8.14（用 wrapper） |
| 本人只在自己的机器运行测试过（Android17） |

## 安装

从 [Releases](https://github.com/shokosa114/Wallhaven-for-Android/releases) 下载最新 APK：

1. 下载 `wallhaven-1.0-release.apk`
2. 允许「安装未知来源应用」
3. 安装后首次启动会请求网络权限

