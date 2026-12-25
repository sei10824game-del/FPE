package com.fpe.client.spec;

import com.fpe.client.model.BbModel;
import com.fpe.client.model.ModelSpec;

public final class PaperblightHostsSpec {
    private PaperblightHostsSpec() {}
    public static final ModelSpec LANA = BbModel.load("host_lana", 0.54f);
    public static final ModelSpec EDWARD = BbModel.load("host_edward", 0.54f);
    public static final ModelSpec OLIVER = BbModel.load("host_oliver", 0.49f);
    public static final ModelSpec THAVEL = BbModel.load("host_thavel", 0.72f);
    public static final ModelSpec CLAIRE = BbModel.load("paperblight_claire", 0.44f);
    public static final ModelSpec ZIP = BbModel.load("host_zip", 0.6f);
}
