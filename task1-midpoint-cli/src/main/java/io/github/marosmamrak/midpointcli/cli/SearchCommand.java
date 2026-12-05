package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectory;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.TypeConversionException;

@Command(name = "search", description =
        "List users whose username, full name or e-mail contains TEXT, ignoring case (and diacritics in names).")
final class SearchCommand extends UserCommand {

    @Parameters(arity = "0..1", defaultValue = "", paramLabel = "TEXT",
            description = "Text to look for; without it, all users are listed.")
    private String text;

    @Option(names = "--limit", paramLabel = "COUNT", defaultValue = "50", converter = LimitInRange.class,
            description = "Maximum users to list, 1 to 1000 (default: ${DEFAULT-VALUE}).")
    private int limit;

    @Override
    void run(UserDirectory users, UserPrinter printer) {
        printer.printTable(users.search(text, limit));
    }

    private static final class LimitInRange implements ITypeConverter<Integer> {

        private static final int MIN = 1;
        private static final int MAX = 1000;

        @Override
        public Integer convert(String value) {
            int limit = Integer.parseInt(value);
            if (limit < MIN || limit > MAX) {
                throw new TypeConversionException("'%s' is not between %d and %d".formatted(value, MIN, MAX));
            }
            return limit;
        }
    }
}
