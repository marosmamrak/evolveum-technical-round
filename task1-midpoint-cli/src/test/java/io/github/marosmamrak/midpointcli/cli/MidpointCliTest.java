package io.github.marosmamrak.midpointcli.cli;

import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.client.BasicCredentials;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.marosmamrak.midpointcli.midpoint.MidpointUserDirectory;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import picocli.CommandLine;

@WireMockTest
class MidpointCliTest {

    private static final String SEARCH = "/midpoint/ws/rest/users/search";
    private static final String LEONARDO = "/midpoint/ws/rest/users/00000000-0000-0000-0000-000000000101";
    private static final String LEONARDO_BEFORE = """
            {"oid": "00000000-0000-0000-0000-000000000101", "name": "leonardo", "fullName": "Leonardo da Vinci",
             "title": "Painter", "activation": {"effectiveStatus": "enabled"}}""";
    private static final String LEONARDO_AFTER = """
            {"oid": "00000000-0000-0000-0000-000000000101", "name": "leonardo", "fullName": "Leonardo da Vinci",
             "activation": {"administrativeStatus": "disabled", "effectiveStatus": "disabled"}}""";
    private static final String RAPHAEL = """
            {"oid": "00000000-0000-0000-0000-000000000102", "name": "raphael"}""";

    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private CommandLine mpuser;

    @BeforeEach
    void connectTo(WireMockRuntimeInfo midpoint) {
        mpuser = MidpointCli.commandLine(Map.of(
                "MIDPOINT_URL", midpoint.getHttpBaseUrl() + "/midpoint/",
                "MIDPOINT_USER", "administrator",
                "MIDPOINT_PASSWORD", "secret"), MidpointUserDirectory::create);
        mpuser.setOut(new PrintWriter(out, true));
        mpuser.setErr(new PrintWriter(err, true));
    }

    @Test
    void searchMatchesTheTextSafelyQuotedAndSaysWhenMoreUsersMatch() {
        stubFor(post(SEARCH).willReturn(okJson(users(LEONARDO_BEFORE, RAPHAEL))));

        assertThat(mpuser.execute("search", "Da \"Vinci", "--limit", "1")).isZero();

        assertThat(out.toString()).contains("leonardo", "Leonardo da Vinci", "enabled").doesNotContain("raphael");
        assertThat(err.toString()).contains("More users match");
        verify(postRequestedFor(urlEqualTo(SEARCH))
                .withBasicAuth(new BasicCredentials("administrator", "secret"))
                .withRequestBody(matchingJsonPath("$.query.filter.text",
                        containing("emailAddress contains[stringIgnoreCase] \"Da \\\"Vinci\"")))
                .withRequestBody(matchingJsonPath("$.query.paging.maxSize", equalTo("2"))));
    }

    @Test
    void updateSendsOneReplacePerAttributeAndShowsTheValuesMidpointStored() {
        stubFor(post(SEARCH).withRequestBody(containing("name =[polyStringNorm]"))
                .willReturn(okJson(users(LEONARDO_BEFORE))));
        stubFor(patch(urlEqualTo(LEONARDO)).willReturn(noContent()));
        stubFor(post(SEARCH).withRequestBody(containing("inOid"))
                .willReturn(okJson(users(LEONARDO_AFTER))));

        assertThat(mpuser.execute("update", "Leonardo", "--set", "administrativeStatus=DISABLED", "--set", "title="))
                .isZero();

        verify(patchRequestedFor(urlEqualTo(LEONARDO))
                .withRequestBody(equalToJson("""
                        {"objectModification": {"itemDelta": [
                            {"modificationType": "replace", "path": "activation/administrativeStatus", "value": "DISABLED"},
                            {"modificationType": "replace", "path": "title"}]}}""", true, false)));
        assertThat(out.toString())
                .contains("\"\" -> \"disabled\"", "\"Painter\" -> \"\"",
                        "effectiveStatus       \"enabled\" -> \"disabled\" (not requested)")
                .doesNotContain("differs from the requested value");
    }

    @Test
    void partialErrorIsAWarningAndExitCode5() {
        stubFor(post(SEARCH).willReturn(okJson(users(LEONARDO_BEFORE))));
        stubFor(patch(urlEqualTo(LEONARDO)).willReturn(jsonResponse("""
                {"object": {"status": "partial_error", "message": "Provisioning to LDAP failed"}}""", 250)));

        assertThat(mpuser.execute("update", "leonardo", "--set", "title=Engineer"))
                .isEqualTo(ExitCode.PARTIAL_ERROR);

        assertThat(err.toString()).contains("HTTP 250", "Provisioning to LDAP failed");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            401 | 4 | midPoint did not accept the username or password (HTTP 401).
            403 | 4 | The midPoint user is not authorized for this operation (HTTP 403).
            409 | 1 | midPoint refused the change: a conflicting object or a policy violation (HTTP 409).
            500 | 1 | midPoint returned HTTP 500.
            """)
    void httpErrorsBecomeAnExitCodeAndAMessageForTheAdministrator(int status, int exitCode, String message) {
        stubFor(post(SEARCH).willReturn(jsonResponse("""
                {"object": {"status": "fatal_error", "message": "Details from midPoint"}}""", status)));

        assertThat(mpuser.execute("get", "leonardo")).isEqualTo(exitCode);

        assertThat(err.toString()).contains("Error: " + message + " Details from midPoint");
    }

    private static String users(String... users) {
        return "{\"object\": {\"object\": [" + String.join(",", users) + "]}}";
    }
}
