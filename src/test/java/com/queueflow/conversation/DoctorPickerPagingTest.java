package com.queueflow.conversation;

import com.queueflow.doctor.Doctor;
import com.queueflow.whatsapp.WhatsAppClient.ListRow;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: with more than 10 doctors WhatsApp silently cut the picker at 10 rows, hiding the rest. */
class DoctorPickerPagingTest {

    private static List<Doctor> doctors(int n) {
        List<Doctor> list = new ArrayList<>();
        for (long i = 1; i <= n; i++) {
            Doctor d = new Doctor();
            d.setId(i);
            d.setName("Dr. Test Doctor " + i);
            list.add(d);
        }
        return list;
    }

    @Test
    void tenOrFewerDoctorsAreAllShownWithoutNavigation() {
        List<ListRow> rows = ConversationEngine.doctorRows(doctors(10), 0);
        assertEquals(10, rows.size());
        assertTrue(rows.stream().allMatch(r -> r.id().startsWith("doctor:")));
    }

    @Test
    void everyDoctorIsReachableAcrossPagesAndNoPageExceedsTheWhatsAppLimit() {
        List<String> reachable = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            List<ListRow> rows = ConversationEngine.doctorRows(doctors(23), page);
            assertTrue(rows.size() <= 10, "page " + page + " has " + rows.size() + " rows");
            rows.stream().filter(r -> r.id().startsWith("doctor:")).forEach(r -> reachable.add(r.id()));
        }
        assertEquals(23, reachable.stream().distinct().count());
        assertTrue(reachable.contains("doctor:5"));
    }

    @Test
    void navigationLoopsFromTheLastPageBackToTheFirst() {
        List<ListRow> first = ConversationEngine.doctorRows(doctors(12), 0);
        assertEquals("doctors:page:1", first.get(first.size() - 1).id());
        List<ListRow> last = ConversationEngine.doctorRows(doctors(12), 1);
        assertEquals(4, last.size()); // doctors 10-12 + back row
        assertEquals("doctors:page:0", last.get(last.size() - 1).id());
    }

    @Test
    void outOfRangePageIsClamped() {
        assertEquals(ConversationEngine.doctorRows(doctors(12), 1), ConversationEngine.doctorRows(doctors(12), 99));
        assertEquals(ConversationEngine.doctorRows(doctors(12), 0), ConversationEngine.doctorRows(doctors(12), -4));
    }
}
