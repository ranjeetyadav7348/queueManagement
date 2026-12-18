package com.queueflow.scheduling;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/slots")
@RequiredArgsConstructor
public class SlotController {

    private final SlotRepository slotRepository;
    private final SlotGenerationService slotGenerationService;

    @GetMapping
    public List<Slot> listForDoctorAndDate(@RequestParam Long doctorId, @RequestParam LocalDate date) {
        return slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(doctorId, date);
    }

    /** Manually (re)generate slots for a date range - normally the nightly job handles this. */
    @PostMapping("/generate")
    public ResponseEntity<Void> generate(@RequestParam LocalDate from, @RequestParam LocalDate toExclusive) {
        slotGenerationService.generateForRange(from, toExclusive);
        return ResponseEntity.accepted().build();
    }
}
