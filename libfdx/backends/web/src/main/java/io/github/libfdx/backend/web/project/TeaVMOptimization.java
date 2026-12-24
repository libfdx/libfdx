package io.github.libfdx.backend.web.project;

import org.teavm.vm.TeaVMOptimizationLevel;

/**
 * Optimization levels for web builds.
 *
 * @author xpenatan
 */
public enum TeaVMOptimization {
    NONE(TeaVMOptimizationLevel.SIMPLE),
    BALANCED(TeaVMOptimizationLevel.ADVANCED),
    AGGRESSIVE(TeaVMOptimizationLevel.FULL);

    private final TeaVMOptimizationLevel teaVMOptimizationLevel;

    TeaVMOptimization(TeaVMOptimizationLevel teaVMOptimizationLevel) {
        this.teaVMOptimizationLevel = teaVMOptimizationLevel;
    }

    TeaVMOptimizationLevel teaVMOptimizationLevel() {
        return teaVMOptimizationLevel;
    }

}
