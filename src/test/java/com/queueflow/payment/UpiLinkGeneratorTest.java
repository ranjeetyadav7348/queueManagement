package com.queueflow.payment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpiLinkGeneratorTest {

    @Test
    void convertsPaiseToRupeesWithTwoDecimalPlaces() {
        String link = UpiLinkGenerator.build("clinic@upi", "Sunrise Clinic", 150000, "Consult fee");
        assertTrue(link.contains("am=1500.00"), link);
    }

    @Test
    void roundTripsAnOddAmountCorrectly() {
        String link = UpiLinkGenerator.build("clinic@upi", "Sunrise Clinic", 4999, "Consult fee");
        assertTrue(link.contains("am=49.99"), link);
    }

    @Test
    void encodesSpacesInPayeeNameAndNote() {
        String link = UpiLinkGenerator.build("clinic@upi", "Sunrise Clinic", 10000, "Dr Mehta consult");
        assertTrue(link.contains("pn=Sunrise+Clinic"), link);
        assertTrue(link.contains("tn=Dr+Mehta+consult"), link);
    }

    @Test
    void startsWithTheUpiScheme() {
        String link = UpiLinkGenerator.build("clinic@upi", "Clinic", 10000, "fee");
        assertEquals("upi://pay?", link.substring(0, 10));
    }
}
