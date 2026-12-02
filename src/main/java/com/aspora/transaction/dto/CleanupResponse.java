package com.aspora.transaction.dto;

import java.time.LocalDateTime;
import java.util.List;

// checked = stuck rows found; a row can also be skipped silently if it finished while we were looking
public record CleanupResponse(
        LocalDateTime cutoff,
        int checked,
        List<String> markedFailed,
        List<String> needsReview) {
}
