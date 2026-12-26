package dev.hireflow;

import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class PipelineService {
    static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "APPLIED", Set.of("SCREENING", "REJECTED"),
            "SCREENING", Set.of("INTERVIEW", "REJECTED"),
            "INTERVIEW", Set.of("OFFER", "REJECTED"),
            "OFFER", Set.of("HIRED", "REJECTED"),
            "HIRED", Set.of(), "REJECTED", Set.of());
    private final RecruitingRepository repository;

    PipelineService(RecruitingRepository repository) { this.repository = repository; }

    @Transactional
    void move(long id, long version, String target) {
        String current = repository.stage(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        if (!TRANSITIONS.get(current).contains(target)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That stage transition is unavailable");
        }
        if (repository.move(id, version, current, target) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Application changed. Reload and retry.");
        }
        repository.recordStage(id, current, target);
    }
}
