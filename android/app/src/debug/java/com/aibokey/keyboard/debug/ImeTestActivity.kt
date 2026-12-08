package com.aibokey.keyboard.debug

import android.app.Activity
import android.os.Bundle
import com.aibokey.keyboard.R

/** Plain editors for keyboard instrumentation tests (debug builds only). */
class ImeTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ime_test)
    }
}
