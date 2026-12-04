package io.github.marosmamrak.midpointcli.cli;

import static io.github.marosmamrak.midpointcli.user.UserAttribute.FAMILY_NAME;
import static io.github.marosmamrak.midpointcli.user.UserAttribute.FULL_NAME;
import static io.github.marosmamrak.midpointcli.user.UserAttribute.GIVEN_NAME;
import static io.github.marosmamrak.midpointcli.user.UserAttribute.TITLE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.marosmamrak.midpointcli.user.SearchResult;
import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import io.github.marosmamrak.midpointcli.user.UserDirectory;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException.UserNotFound;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class UpdateCommandTest {

    private static final String NEW_LINE = System.lineSeparator();

    private final InMemoryDirectory directory = new InMemoryDirectory();
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private final CommandLine mpuser = MidpointCli.commandLine(
            Map.of("MIDPOINT_URL", "http://midpoint", "MIDPOINT_USER", "administrator", "MIDPOINT_PASSWORD", "secret"),
            (url, username, password, problems) -> directory);

    UpdateCommandTest() {
        mpuser.setOut(new PrintWriter(out, true));
        mpuser.setErr(new PrintWriter(err, true));
    }

    @Test
    void showsWhatMidpointStoredIncludingValuesItChangedOnItsOwn() {
        assertThat(mpuser.execute("update", "leonardo", "--set", "givenName=Leo", "--set", "title=Painter")).isZero();

        assertThat(out.toString()).contains(
                "\"Leonardo\" -> \"Leo\"" + NEW_LINE,
                "\"\" -> \"PAINTER\" (differs from the requested value)",
                "\"Leonardo da Vinci\" -> \"Leo da Vinci\" (not requested)");
    }

    @Test
    void unknownUserIsReportedWithExitCode3AndNothingIsUpdated() {
        assertThat(mpuser.execute("update", "nobody", "--set", "title=Engineer")).isEqualTo(ExitCode.NOT_FOUND);

        assertThat(err.toString()).contains("Error: No user 'nobody'");
        assertThat(directory.updated).isFalse();
    }

    private static final class InMemoryDirectory implements UserDirectory {

        private static final String OID = "00000000-0000-0000-0000-000000000101";

        private User leonardo = new User(OID,
                Map.of(GIVEN_NAME, "Leonardo", FAMILY_NAME, "da Vinci", FULL_NAME, "Leonardo da Vinci"), "", "enabled");
        private boolean updated;

        @Override
        public SearchResult search(String text, int limit) {
            return new SearchResult(List.of(leonardo), false);
        }

        @Override
        public User get(String nameOrOid) {
            if (!List.of("leonardo", OID).contains(nameOrOid)) {
                throw new UserNotFound("No user '" + nameOrOid + "'");
            }
            return leonardo;
        }

        @Override
        public void update(String oid, Map<UserAttribute, String> newValues) {
            updated = true;
            Map<UserAttribute, String> stored = new HashMap<>(leonardo.attributes());
            stored.putAll(newValues);
            stored.computeIfPresent(TITLE, (title, value) -> value.toUpperCase());
            stored.put(FULL_NAME, stored.get(GIVEN_NAME) + " " + stored.get(FAMILY_NAME));
            leonardo = new User(OID, stored, "", "enabled");
        }
    }
}
