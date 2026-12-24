package com.ms.jhaanko.autoadjust

enum class AutoAdjustState {
    IDLE,

    /** From the button tap until a result: the app shows a plain screen and the character stays away. */
    RUNNING,
    DONE,
    FAILED,
}
