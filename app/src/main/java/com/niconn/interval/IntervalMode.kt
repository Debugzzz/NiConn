package com.niconn.interval

/** 间隔拍摄的两种工作方式。 */
enum class IntervalMode {
    /** App 端控制：App 设置间隔/张数，并按计划逐张触发相机拍摄。 */
    APP_CONTROLLED,
    /** 相机内置：参数在相机菜单设置，App 读取配置并直接启停/监控相机内置间隔拍摄。 */
    CAMERA_BUILT_IN,
}
