package com.carddemo.posting.output;

import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.DailyReject;
import com.carddemo.posting.store.DailyRejectRepository;
import com.carddemo.posting.store.PostingRunRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** {@code GET /runs/{id}/rejects}: the run's rejects in the reject file's format. */
@RestController
public class RejectsController {

    private final PostingRunRepository runs;
    private final DailyRejectRepository rejects;

    public RejectsController(PostingRunRepository runs, DailyRejectRepository rejects) {
        this.runs = runs;
        this.rejects = rejects;
    }

    /** The same bytes as the reject file: one 430-character record per line, in input order. */
    @GetMapping(value = "/runs/{id}/rejects", produces = "text/plain;charset=ISO-8859-1")
    public byte[] rejects(@PathVariable("id") long runId) {
        if (runs.findById(runId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No posting run " + runId);
        }
        StringBuilder body = new StringBuilder();
        for (DailyReject r : rejects.findByRunId(runId)) {
            body.append(RejectRecord.format(r.tranData(), r.reasonCode(), r.reasonDesc())).append('\n');
        }
        return body.toString().getBytes(RecordFile.CHARSET);
    }
}
