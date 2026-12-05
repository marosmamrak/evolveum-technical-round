package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.midpoint.MidpointUserDirectory;
import io.github.marosmamrak.midpointcli.user.ProblemListener;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import io.github.marosmamrak.midpointcli.user.UserDirectory;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException;
import java.io.Console;
import java.util.Map;
import java.util.regex.Pattern;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.ScopeType;
import picocli.CommandLine.Spec;
import picocli.CommandLine.TypeConversionException;

@Command(name = "mpuser", version = "mpuser 0.1.0", mixinStandardHelpOptions = true, scope = ScopeType.INHERIT,
        description = "Search and update midPoint users through the midPoint REST API.",
        subcommands = {SearchCommand.class, GetCommand.class, UpdateCommand.class},
        exitCodeOnInvalidInput = ExitCode.USAGE,
        exitCodeListHeading = "%nExit codes:%n",
        exitCodeList = {
            ExitCode.OK + ":Success",
            ExitCode.ERROR + ":Error",
            ExitCode.USAGE + ":Invalid command line",
            ExitCode.NOT_FOUND + ":User not found",
            ExitCode.ACCESS_DENIED + ":Wrong credentials or not authorized",
            ExitCode.PARTIAL_ERROR + ":midPoint completed the operation only in part (HTTP 250)"})
public final class MidpointCli {

    private static final Pattern HTTP_URL = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);

    private final Map<String, String> environment;
    private final UserDirectoryFactory userDirectories;

    @Spec
    private CommandSpec spec;

    @Option(names = "--url", paramLabel = "URL", scope = ScopeType.INHERIT,
            description = "midPoint URL, e.g. https://demo.evolveum.com/midpoint (default: $MIDPOINT_URL).")
    private String urlOption;

    @Option(names = {"-u", "--user"}, paramLabel = "USERNAME", scope = ScopeType.INHERIT,
            description = "midPoint username (default: $MIDPOINT_USER). "
                    + "The password is taken from $MIDPOINT_PASSWORD or asked for.")
    private String usernameOption;

    private MidpointCli(Map<String, String> environment, UserDirectoryFactory userDirectories) {
        this.environment = environment;
        this.userDirectories = userDirectories;
    }

    public static void main(String[] args) {
        System.exit(commandLine(System.getenv(), MidpointUserDirectory::create).execute(args));
    }

    static CommandLine commandLine(Map<String, String> environment, UserDirectoryFactory userDirectories) {
        return new CommandLine(new MidpointCli(environment, userDirectories))
                .registerConverter(UserAttribute.class, MidpointCli::userAttribute)
                .setExecutionExceptionHandler((error, commandLine, parseResult) -> reported(error, commandLine));
    }

    private static int reported(Exception error, CommandLine commandLine) {
        commandLine.getErr().println("Error: " + error.getMessage());
        if (!(error instanceof UserDirectoryException)) {
            error.printStackTrace(commandLine.getErr());
        }
        return ExitCode.of(error);
    }

    UserDirectory userDirectory(ProblemListener problems) {
        String url = midpointUrl();
        String username = optionOrEnvironment(usernameOption, "--user", "MIDPOINT_USER");
        return userDirectories.create(url, username, password(username), problems);
    }

    private String midpointUrl() {
        String url = optionOrEnvironment(urlOption, "--url", "MIDPOINT_URL");
        if (!HTTP_URL.matcher(url).matches()) {
            throw usageError("The midPoint URL must start with http:// or https://, "
                    + "e.g. https://demo.evolveum.com/midpoint");
        }
        return url;
    }

    private static UserAttribute userAttribute(String attributeName) {
        return UserAttribute.named(attributeName).orElseThrow(() -> new TypeConversionException(
                "'%s' is not one of %s".formatted(attributeName, UserAttribute.attributeNames())));
    }

    private String optionOrEnvironment(String option, String optionName, String variable) {
        String value = option != null ? option : environment.get(variable);
        if (value == null || value.isBlank()) {
            throw usageError("Missing " + optionName + " (or set " + variable + ")");
        }
        return value;
    }

    private String password(String username) {
        String password = environment.get("MIDPOINT_PASSWORD");
        if (password != null) {
            return password;
        }
        Console console = System.console();
        if (console == null) {
            throw usageError("Set MIDPOINT_PASSWORD; the password can be asked for only at a terminal, "
                    + "without redirected input or output");
        }
        char[] typed = console.readPassword("Password for %s: ", username);
        if (typed == null) {
            throw usageError("No password entered");
        }
        return new String(typed);
    }

    private ParameterException usageError(String message) {
        return new ParameterException(spec.commandLine(), message);
    }
}
