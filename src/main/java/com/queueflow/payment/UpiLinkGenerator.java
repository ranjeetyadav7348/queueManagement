package com.queueflow.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Builds a UPI deep link ({@code upi://pay?...}) that opens directly in any UPI app
 * (GPay, PhonePe, Paytm, ...) with the amount and payee pre-filled. This is the entire
 * "payment integration" here - there's no PSP webhook or reconciliation, just a link and
 * a front-desk-confirmed paid status (QueueService.markPaid). Good enough for "collect the
 * consult fee without a cash counter queue," not for unattended/automatic reconciliation.
 */
public final class UpiLinkGenerator {

    private UpiLinkGenerator() {}

    public static String build(String vpa, String payeeName, long amountPaise, String note) {
        BigDecimal rupees = BigDecimal.valueOf(amountPaise, 2).setScale(2, RoundingMode.UNNECESSARY);
        return "upi://pay?pa=%s&pn=%s&am=%s&cu=INR&tn=%s".formatted(
                encode(vpa), encode(payeeName), rupees.toPlainString(), encode(note));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
