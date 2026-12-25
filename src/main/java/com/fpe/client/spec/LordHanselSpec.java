package com.fpe.client.spec;

import com.fpe.client.model.BbModel;
import com.fpe.client.model.ModelSpec;

/** forms by variant: 0 Matured, 1 Premature, 2 True Form */
public final class LordHanselSpec {
    private LordHanselSpec() {}
    public static final ModelSpec MATURED = BbModel.load("lord_hansel", 1.61f);
    public static final ModelSpec PREMATURE = BbModel.load("lord_hansel_premature", 1.61f);
    public static final ModelSpec TRUE_FORM = BbModel.load("lord_hansel_true", 2.03f);
}
