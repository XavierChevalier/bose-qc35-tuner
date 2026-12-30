package io.github.xavierchevalier.qc35tuner

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel

// Names and icons of the levels. widget.xml and widget_preview.xml name them again: a layout cannot call this code.

@get:StringRes
val NoiseLevel.label: Int
    get() = when (this) {
        NoiseLevel.HIGH -> R.string.level_high
        NoiseLevel.LOW -> R.string.level_low
        NoiseLevel.OFF -> R.string.level_off
    }

@get:DrawableRes
val NoiseLevel.icon: Int
    get() = when (this) {
        NoiseLevel.HIGH -> R.drawable.ic_level_high
        NoiseLevel.LOW -> R.drawable.ic_level_low
        NoiseLevel.OFF -> R.drawable.ic_level_off
    }

@get:StringRes
val Problem.label: Int
    get() = when (this) {
        Problem.PERMISSION_MISSING -> R.string.problem_permission
        Problem.BLUETOOTH_OFF -> R.string.problem_bluetooth
        Problem.NO_HEADPHONES -> R.string.problem_no_headphones
        Problem.UNREACHABLE -> R.string.problem_unreachable
        Problem.UNSUPPORTED -> R.string.problem_unsupported
    }
