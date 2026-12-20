package com.lexiang.tv.tool.core

/** Brand-specific ADB enablement paths, adapted from the public guides in ORVIA. */
data class AdbGuide(val brand: String, val alias: String, val path: String, val note: String)

object AdbGuides {
    val all: List<AdbGuide> = listOf(
        AdbGuide("通用 · Android TV / Google TV", "Nvidia Shield / Chromecast with Google TV 等", "设置 → 系统 → 关于 → 连点「版本号」7 次 → 返回「系统」→ 开发者选项 → 打开「USB 调试」和「网络调试（ADB over network）」", "Google TV 部分机型「网络调试」在开发者选项最底部，需要电视和手机在同一 Wi-Fi。"),
        AdbGuide("通用 · 安卓智能投影 / 盒子", "无品牌或白牌机", "设置 → 关于本机 → 连续点「版本号 / 系统版本」7 次 → 回到设置找「开发者选项」→ 打开「USB 调试」；有「网络调试 / ADB over Network」一并打开", "找不到开发者选项时，多数是设置被厂商精简，可用遥控器的「菜单 + 上上下下」等工程入口，或直接找售后要 ADB 开关。"),
        AdbGuide("极米 XGIMI", "GMUI / 极米投影", "设置 → 系统设置 → 关于本机 → 连点「版本号」7 次 → 返回系统设置 → 高级设置 → 开发者选项 → 打开「USB 调试」「ADB 网络调试」", "GMUI 的「ADB 网络调试」在开发者选项里叫「网络 ADB」；打开后端口默认 5555。"),
        AdbGuide("坚果 JMGO", "火乐 / JMGO OS", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」与「网络 ADB」", "老款 JMGO OS 在「设置 → 系统 → 开发者选项」；坚果部分机型需要先在「更多设置」里解锁。"),
        AdbGuide("当贝 Dangbei", "当贝投影 / 当贝盒子", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「ADB 调试」和「网络 ADB 调试」", "当贝系统自带「ADB 调试」开关，打开后一般无需再点确认弹窗。"),
        AdbGuide("小米 / 米家 MIUI TV", "小米电视 / 米家投影", "设置 → 关于 → 连点「版本号」7 次 → 账号与安全 → ADB 调试 → 打开「USB 调试」和「网络调试」", "MIUI TV 打开 ADB 需要登录小米账号；首次连接时电视会弹出「允许 USB 调试吗」，必须用遥控器点「确定」。"),
        AdbGuide("峰米 Formovie", "FengOS", "设置 → 系统 → 开发者选项 → 打开「USB 调试」「网络 ADB」；部分固件在「关于 → 版本号」连点 7 次后才会出现开发者选项", "峰米的网络 ADB 打开后建议在路由器里给投影仪固定 IP，避免重连时找不到设备。"),
        AdbGuide("大眼橙", "Orange / 大眼橙投影", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", "部分型号的开发者选项需要插上 USB 线后才会显示「USB 调试」开关。"),
        AdbGuide("腾讯极光投影", "极光 TV", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」和「网络调试」", "极光系统的「网络调试」开关可能叫「远程调试」。"),
        AdbGuide("小明投影", "小明 Q 系列", "设置 → 系统设置 → 开发者选项 → 打开「USB 调试」", "系统为深度定制 Android，若设置里没有开发者选项，用「关于本机 → 版本号」连点 7 次解锁。"),
        AdbGuide("慧示 Wesee", "慧示投影", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("酷乐视 Coolux", "酷乐视投影", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", "老机型可能是「设置 → 其他设置 → 开发人员选项」。"),
        AdbGuide("天猫魔屏", "天猫魔屏 / 阿里 TV", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」「网络调试」", "YunOS 机型部分没有标准 ADB，需先在应用市场装「ADB 开关」类工具。"),
        AdbGuide("Vidda", "海信子品牌", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」和「网络调试」", "与海信聚好看系统同源，ADB 开关位置基本一致。"),
        AdbGuide("光米", "光米投影", "设置 → 关于本机 → 连点版本号 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("先导", "先导投影", "设置 → 系统设置 → 开发者选项 → 打开「USB 调试」", "部分机型需在工厂菜单里开启 ADB，建议联系售后。"),
        AdbGuide("轰天炮", "轰天炮投影", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("瑞格尔 Rigal", "瑞格尔投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", "低配机型可能没有网络调试，只能用 USB 线。"),
        AdbGuide("微影", "微影投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("知麻", "知麻投影", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("万播", "万播投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("山水 Sansui", "山水投影 / 电视", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("纽曼 Newsmy", "纽曼投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("联想 Lenovo", "小新投影 / 联想电视", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("神画", "神画投影", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("极影", "极影投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("爱普生 Epson", "Android TV 机型（EF 系列等）", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」和「网络调试」", "非 Android TV 的爱普生商用机（如 CB 系列）没有 ADB，只能走投影协议控制。"),
        AdbGuide("明基 BenQ", "Android 智能投影机型", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", "明基大部分商用投影是非智能系统，不支持 ADB；只有安卓智能机型可开。"),
        AdbGuide("索尼 Sony", "Android TV 投影 / 电视", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」「网络调试」", ""),
        AdbGuide("JVC", "D-ILA 投影", "多数为专用系统，不支持 ADB", "JVC 投影基本没有 Android 系统，ORVIA 的 ADB 功能用不上。"),
        AdbGuide("松下 Panasonic", "Android TV 机型", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", "非安卓机型不支持 ADB。"),
        AdbGuide("夏普 Sharp", "Android TV 机型", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", "非安卓机型不支持 ADB。"),
        AdbGuide("奥图码 Optoma", "Android 智能机型", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", "商用机型多为非智能系统，无 ADB。"),
        AdbGuide("优派 ViewSonic", "Android 智能机型", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("宏碁 Acer", "Android 智能投影", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("丽讯 Vivitek", "Android 智能机型", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("富可视 InFocus", "Android 智能机型", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("卡西欧 Casio", "投影", "不支持 ADB", "卡西欧投影为非安卓系统，无法使用 ORVIA 的 ADB 接管功能。"),
        AdbGuide("LG CineBeam", "webOS 投影", "webOS 不支持标准 ADB，需用「Developer Mode」应用 + LG 开发者账号（走 sdb，不是 adb）", "ORVIA 依赖标准 ADB，LG webOS 机型无法接管桌面；建议换 Android 机型。"),
        AdbGuide("三星 Samsung", "The Freestyle / Tizen", "Tizen 不支持 ADB，需在「应用 → 开发者模式」开 sdb", "Tizen 的 sdb 与 adb 不通用，ORVIA 不支持该机型。"),
        AdbGuide("海信 Hisense", "聚好看 JUUI", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」「网络调试」", "部分聚好看版本把 ADB 开关放在「设置 → 更多设置 → 开发者选项」，打开时会要求输入验证码。"),
        AdbGuide("TCL / 雷鸟", "灵控桌面 / FFALCON", "设置 → 系统 → 开发者选项 → 打开「USB 调试」和「网络调试」；找不到时进「更多设置 → 关于」连点版本号", "TCL 部分机型需要在电视上确认「允许调试」弹窗；少数机型网络 ADB 端口是 5556/5557，扫不到时在 IP 栏填 电视IP:端口。"),
        AdbGuide("创维 / 酷开", "Coocaa", "设置 → 关于本机 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", "酷开系统部分机型需用「工厂模式」密码进入开发者选项；部分机型网络 ADB 端口非 5555，可用扫描或填 电视IP:端口。"),
        AdbGuide("长虹 Changhong", "长虹电视 / 投影", "设置 → 关于 → 开发者选项 → 打开「USB 调试」", "部分机型开发者选项被隐藏，需工厂菜单密码。"),
        AdbGuide("康佳 Konka", "康佳电视 / 投影", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("海尔 Haier", "海尔电视", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("飞利浦 Philips", "Android TV 机型", "设置 → 系统 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("华为 / 荣耀", "智慧屏 HarmonyOS", "设置 → 系统和更新 → 开发者选项 → 打开「USB 调试」（需登录华为账号，部分型号不开放）", "HarmonyOS 智慧屏对第三方桌面限制很严，即使连上 ADB，「设为默认桌面」也多半会被系统拒绝，ORVIA 会在执行前如实拦截。"),
        AdbGuide("中兴 ZTE", "中兴电视 / 盒子", "设置 → 系统 → 开发者选项 → 打开「USB 调试」", ""),
        AdbGuide("小米盒子 / 天猫魔盒 / 创维盒子", "电视盒子", "设置 → 关于 → 连点「版本号」7 次 → 开发者选项 → 打开「USB 调试」「网络调试」", "盒子类设备默认端口 5555，同一 Wi-Fi 下可直接用 IP 连接。"),
    )

    fun search(query: String): List<AdbGuide> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { it.brand.contains(q, true) || it.alias.contains(q, true) || it.path.contains(q, true) }
    }
}
