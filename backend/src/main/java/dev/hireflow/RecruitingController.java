package dev.hireflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class RecruitingController {
    record Job(@NotBlank @Size(max=160) String title, @NotBlank @Size(max=8000) String description) {}
    enum JobState { OPEN, CLOSED }
    record JobStateChange(@NotNull JobState expectedState, @NotNull JobState state) {}
    record Candidate(@NotBlank @Size(max=160) String name, @NotBlank @Email @Size(max=254) String email) {}
    record Application(@Positive long jobId, @Positive long candidateId) {}
    record Move(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max=16) String stage) {}

    private final RecruitingRepository repository;
    private final PipelineService pipeline;
    RecruitingController(RecruitingRepository repository, PipelineService pipeline) {
        this.repository = repository;
        this.pipeline = pipeline;
    }

    @GetMapping("/health") Map<String, String> health() {
        repository.health();
        return Map.of("status", "ok");
    }

    @GetMapping("/jobs") List<Map<String, Object>> jobs(
            @RequestParam(defaultValue="0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue="") @Size(max=160) String q) {
        return repository.jobs(page, q);
    }

    @PostMapping("/jobs") @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> addJob(@Valid @RequestBody Job job) {
        return Map.of("id", repository.addJob(job.title().strip(), job.description().strip()));
    }

    @PatchMapping("/jobs/{id}/state") @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeJobState(@PathVariable @Positive long id, @Valid @RequestBody JobStateChange change) {
        if (change.expectedState() == change.state()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different job status");
        }
        if (!repository.changeJobState(id, change.expectedState().name(), change.state().name())) {
            if (!repository.hasJob(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job status changed. Reload and try again.");
        }
    }

    @GetMapping("/candidates") List<Map<String, Object>> candidates(
            @RequestParam(defaultValue="0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue="") @Size(max=160) String q) {
        return repository.candidates(page, q);
    }

    @PostMapping("/candidates") @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> addCandidate(@Valid @RequestBody Candidate candidate) {
        return Map.of("id", repository.addCandidate(candidate.name().strip(), candidate.email().toLowerCase(Locale.ROOT)));
    }

    @GetMapping("/applications") List<Map<String, Object>> applications(
            @RequestParam(defaultValue="0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue="") @Size(max=16) String stage) {
        return repository.applications(page, stage);
    }

    @PostMapping("/applications") @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> apply(@Valid @RequestBody Application application) {
        return Map.of("id", repository.addApplication(application.jobId(), application.candidateId()).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Choose an open job and an existing candidate")));
    }

    @PatchMapping("/applications/{id}/stage") @ResponseStatus(HttpStatus.NO_CONTENT)
    void move(@PathVariable long id, @Valid @RequestBody Move request) {
        pipeline.move(id, request.version(), request.stage());
    }

    @GetMapping("/applications/{id}/history") List<Map<String, Object>> history(@PathVariable long id) {
        if (repository.stage(id).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return repository.history(id);
    }

    @GetMapping("/metrics") List<Map<String, Object>> metrics() { return repository.metrics(); }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "This record conflicts with existing data");
    }
}
