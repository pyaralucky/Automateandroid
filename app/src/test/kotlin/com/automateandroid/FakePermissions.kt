package com.automateandroid

import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat

/** Answers permission requests in place of the user. */
class FakePermissions(var allow: Boolean = false) : ActivityResultRegistryOwner {
    val asked = mutableListOf<Any?>()

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            asked += input
            val answer: Any = if (input is Array<*>) input.associateWith { allow } else allow
            dispatchResult(requestCode, answer)
        }
    }
}
