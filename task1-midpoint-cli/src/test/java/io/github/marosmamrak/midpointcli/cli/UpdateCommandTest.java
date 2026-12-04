package io.github.marosmamrak.midpointcli.cli;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.marosmamrak.midpointcli.user.SearchResult;
import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import io.github.marosmamrak.midpointcli.user.UserDirectory;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException.UserNotFound;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class UpdateCommandTest {

    @Test
    void unknownUserIsReportedWithExitCode3AndNothingIsModified() {
        EmptyDirectory directory = new EmptyDirectory();
        StringWriter err = new StringWriter();
        Map<String, String> environment = Map.of(
                "MIDPOINT_URL", "http://midpoint", "MIDPOINT_USER", "administrator", "MIDPOINT_PASSWORD", "secret");
        CommandLine mpuser = MidpointCli.commandLine(environment, (url, username, password, problems) -> directory);
        mpuser.setErr(new PrintWriter(err, true));

        assertThat(mpuser.execute("update", "nobody", "--set", "title=Engineer")).isEqualTo(ExitCode.NOT_FOUND);

        assertThat(err.toString()).contains("Error: No user 'nobody'");
        assertThat(directory.updated).isFalse();
    }

    private static final class EmptyDirectory implements UserDirectory {

        private boolean updated;

        @Override
        public SearchResult search(String text, int limit) {
            return new SearchResult(List.of(), false);
        }

        @Override
        public User get(String nameOrOid) {
            throw new UserNotFound("No user '" + nameOrOid + "'");
        }

        @Override
        public void update(String oid, Map<UserAttribute, String> newValues) {
            updated = true;
        }
    }
}
