package in.govassist.model;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * One phone call. status: requested, completed, not_answered or failed.
 * heard: attribute -> the caller's words; saved: attribute -> the value saved from them.
 */
public record CallRecord(long id, long profileId, String phone, String language, String callId, String status,
                         List<String[]> transcript, Map<String, String> heard, Map<String, Object> saved,
                         LocalDateTime createdAt) {}
