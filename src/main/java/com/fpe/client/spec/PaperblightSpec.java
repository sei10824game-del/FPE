package com.fpe.client.spec;

import com.fpe.client.model.BbModel;
import com.fpe.client.model.ModelSpec;

public final class PaperblightSpec {
    private PaperblightSpec() {}

    public static final ModelSpec FIRST = BbModel.load("paperblight", 0.57f);
    public static final ModelSpec SECOND = BbModel.load("paperblight_phase2", 0.84f);
    public static final ModelSpec THIRD = BbModel.load("paperblight_phase3", 1.1f);
}
