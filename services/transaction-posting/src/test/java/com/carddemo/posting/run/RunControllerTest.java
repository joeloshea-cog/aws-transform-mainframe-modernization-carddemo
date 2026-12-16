package com.carddemo.posting.run;

import com.carddemo.posting.SampleData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import static org.assertj.core.api.Assertions.assertThat;

/** Plan S2, check 5: the REST entry point, over HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "posting.test.fakes=true")
@Tag("REQ-F-013") @Tag("REQ-F-029")
class RunControllerTest {

    @Autowired TestRestTemplate rest;
    @Autowired Fakes.FakeValidator validator;
    @Autowired Fakes.FakePoster poster;
    @Autowired Fakes.FakeRejectSink rejectSink;

    @BeforeEach
    void reset() {
        validator.reset();
        poster.reset();
        rejectSink.reset();
    }

    private ResponseEntity<JsonNode> upload(Resource file) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", file);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return rest.postForEntity("/runs", new HttpEntity<>(form, headers), JsonNode.class);
    }

    @Test
    void check5_postRunsReturnsARunIdAndGetReturnsProcessedRejectedAndReturnCode() {
        validator.rejectEvery = 3;

        ResponseEntity<JsonNode> created = upload(new FileSystemResource(SampleData.DAILY_TRANSACTIONS));

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long runId = created.getBody().get("runId").asLong();
        assertThat(runId).isPositive();
        assertThat(created.getHeaders().getLocation().getPath()).isEqualTo("/runs/" + runId);

        ResponseEntity<JsonNode> got = rest.getForEntity("/runs/" + runId, JsonNode.class);

        assertThat(got.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode run = got.getBody();
        assertThat(run.get("runId").asLong()).isEqualTo(runId);
        assertThat(run.get("inputName").asText()).isEqualTo("dailytran.txt");
        assertThat(run.get("processed").asInt()).isEqualTo(300);
        assertThat(run.get("rejected").asInt()).isEqualTo(100);
        assertThat(run.get("returnCode").asInt()).isEqualTo(4);
        assertThat(poster.postedIds).hasSize(200);
        assertThat(rejectSink.rejects).hasSize(100);
    }

    @Test
    void aSecondRunGetsItsOwnIdAndNoRejectsGivesReturnCode0() {
        long first = upload(new FileSystemResource(SampleData.DAILY_TRANSACTIONS)).getBody().get("runId").asLong();
        poster.reset();
        JsonNode second = upload(new FileSystemResource(SampleData.DAILY_TRANSACTIONS)).getBody();

        assertThat(second.get("runId").asLong()).isGreaterThan(first);
        assertThat(second.get("returnCode").asInt()).isZero();
        assertThat(second.get("rejected").asInt()).isZero();
    }

    @Test
    void aBadUploadIsARunWithReturnCode16() {
        Resource bad = new ByteArrayResource("too short\n".getBytes()) {
            @Override
            public String getFilename() {
                return "bad.txt";
            }
        };

        JsonNode run = upload(bad).getBody();

        assertThat(run.get("returnCode").asInt()).isEqualTo(16);
        assertThat(run.get("processed").asInt()).isZero();
        assertThat(run.get("error").asText()).contains("line 1 is 9 characters, not 350");
        assertThat(rest.getForEntity("/runs/" + run.get("runId").asLong(), JsonNode.class)
                .getBody().get("returnCode").asInt()).isEqualTo(16);
    }

    @Test
    void anUnknownRunIs404() {
        assertThat(rest.getForEntity("/runs/999999", JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
