package com.zyro.app

import android.content.Context

/**
 * HandsBridge.kt
 * File 3 of 3: PlaybookRunner ke plan ko seedha aapke UI executor (Hands) se
 * chalata hai aur UPI PIN / payment par safely ruk kar user ko control deta hai.
 */
class HandsBridge(
    private val executeStep: (stepInstruction: String, landmarks: List<String>, packageName: String) -> Boolean,
    private val pauseForUser: (reason: String) -> Unit,
    private val onFallbackToBrain: (plan: PlaybookRunner.ExecutionPlan.UiSteps, failedStep: String) -> Unit = { _, _ -> }
) {
    fun executePlan(context: Context, plan: PlaybookRunner.ExecutionPlan): Boolean {
        return when (plan) {
            is PlaybookRunner.ExecutionPlan.DirectIntent -> {
                try {
                    context.startActivity(plan.intent)
                    true
                } catch (_: Exception) {
                    false
                }
            }

            is PlaybookRunner.ExecutionPlan.UiSteps -> {
                val launched = PlaybookRunner.launchApp(context, plan.packageName)
                if (!launched) {
                    onFallbackToBrain(plan, "Failed to launch ${plan.packageName}")
                    return false
                }
                runUiSteps(plan)
            }

            is PlaybookRunner.ExecutionPlan.FallbackLaunch -> {
                if (plan.packageName.isNotBlank()) {
                    PlaybookRunner.launchApp(context, plan.packageName)
                }
                false
            }
        }
    }

    fun runUiSteps(plan: PlaybookRunner.ExecutionPlan.UiSteps): Boolean {
        val lastIdx = plan.steps.lastIndex
        val hasWarning = plan.safetyWarning.isNotBlank()
        for (index in 0..lastIdx) {
            if (Agent.wasCancelled) return false
            if (index == lastIdx && hasWarning) {
                pauseForUser("${plan.appName}: ${plan.safetyWarning}")
                return true
            }

            val step = plan.steps[index]
            val ok = executeStep(step, plan.uiLandmarks, plan.packageName)
            if (!ok) {
                onFallbackToBrain(plan, step)
                return false
            }
        }
        return true
    }
}