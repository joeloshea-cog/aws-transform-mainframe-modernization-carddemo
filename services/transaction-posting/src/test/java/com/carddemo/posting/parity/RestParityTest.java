package com.carddemo.posting.parity;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.output.TableExporter;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.SampleDataLoader;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** The REST entry point with every real part: the same sample run, compared with the COBOL output. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "spring.datasource.url=jdbc:h2:mem:parity-rest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@Tag("parity")
@Tag("REQ-F-013") @Tag("REQ-F-020") @Tag("REQ-F-029") @Tag("REQ-F-037")
class RestParityTest {

    private static final Path EXPECTED = Path.of(System.getProperty("carddemo.repoDir", "../.."))
            .resolve("parity/expected/sample");

    @Autowired TestRestTemplate rest;
    @Autowired SampleDataLoader loader;
    @Autowired TableExporter exporter;

    @Test
    void aRunStartedOverRestGivesTheCobolCountsRejectsAndBalances() {
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new FileSystemResource(SampleData.DAILY_TRANSACTIONS));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        long runId = rest.postForEntity("/runs", new HttpEntity<>(form, headers), JsonNode.class)
                .getBody().get("runId").asLong();

        JsonNode run = rest.getForObject("/runs/" + runId, JsonNode.class);
        assertThat(run.get("processed").asInt()).isEqualTo(300);
        assertThat(run.get("rejected").asInt()).isEqualTo(38);
        assertThat(run.get("returnCode").asInt()).isEqualTo(4);
        RecordFileDiff.assertIdentical("GET /runs/{id}/rejects against sample/dalyrejs.txt",
                RecordFileDiff.read(EXPECTED.resolve("dalyrejs.txt")),
                rest.getForObject("/runs/" + runId + "/rejects", byte[].class));
        RecordFileDiff.assertIdentical("account table against sample/acctdata.txt",
                RecordFileDiff.read(EXPECTED.resolve("acctdata.txt")), lines(TableExporter.Table.ACCOUNTS));
        RecordFileDiff.assertIdentical("tran_cat_balance table against sample/tcatbal.txt",
                RecordFileDiff.read(EXPECTED.resolve("tcatbal.txt")), lines(TableExporter.Table.TCATBAL));
    }

    private byte[] lines(TableExporter.Table table) {
        return (String.join("\n", exporter.records(table)) + "\n").getBytes(RecordFile.CHARSET);
    }
}
