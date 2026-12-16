package com.carddemo.posting.run;

import com.carddemo.posting.store.PostingRun;
import com.carddemo.posting.store.PostingRunRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/runs")
public class RunController {

    /** {@code error} is only set in the answer to the POST that ran it; it is not stored. */
    public record RunResponse(long runId, String inputName, LocalDateTime startedAt, LocalDateTime finishedAt,
                              Integer processed, Integer rejected, Integer returnCode, String error) {
    }

    private final PostingRunner runner;
    private final PostingRunRepository runs;

    public RunController(PostingRunner runner, PostingRunRepository runs) {
        this.runner = runner;
        this.runs = runs;
    }

    /**
     * Runs the uploaded daily transaction file (form field {@code file}) to its end and answers
     * 201 with the run. A run that stopped on a failure is still a run: 201 with return code 16.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<RunResponse> start(@RequestParam("file") MultipartFile file) throws IOException {
        Path input = Files.createTempFile("dailytran-", ".txt");
        try {
            file.transferTo(input);
            String name = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
            RunResult result = runner.run(name, input, null, new PrintStream(OutputStream.nullOutputStream()));
            return ResponseEntity.created(URI.create("/runs/" + result.runId()))
                    .body(response(find(result.runId()), result.error()));
        } finally {
            Files.deleteIfExists(input);
        }
    }

    @GetMapping("/{id}")
    public RunResponse get(@PathVariable long id) {
        return response(find(id), null);
    }

    private PostingRun find(long id) {
        return runs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No run " + id));
    }

    private static RunResponse response(PostingRun run, String error) {
        return new RunResponse(run.runId(), run.inputName(), run.startedAt(), run.finishedAt(),
                run.processed(), run.rejected(), run.returnCode(), error);
    }
}
