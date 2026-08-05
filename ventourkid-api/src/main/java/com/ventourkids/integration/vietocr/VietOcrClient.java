package com.ventourkids.integration.vietocr;

import java.math.BigDecimal;
import java.util.List;

public interface VietOcrClient {

    VietOcrExtractAmountsResponse extractAmounts(
            String pdfText,
            List<byte[]> pagePngBytes,
            BigDecimal proposalTotal,
            BigDecimal proposalDeposit);
}
