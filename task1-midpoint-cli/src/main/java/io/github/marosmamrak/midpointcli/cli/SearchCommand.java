package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectory;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.TypeConversionException;

@Command(name = "search",
        description = "List users whose username, full name or e-mail contains TEXT, ignoring case and diacritics.")
final class SearchCommand extends UserCommand {

    @Parameters(arity = "0..1", defaultValue = "", paramLabel = "TEXT")
    private String text;

    @Option(names = "--limit", paramLabel = "COUNT", defaultValue = "50", converter = PositiveNumber.class,
            description = "Maximum users to list (default: ${DEFAULT-VALUE}).")
    private int limit;

    @Override
    void run(UserDirectory users, UserPrinter printer) {
        printer.printTable(users.search(text, limit));
    }

    private static final class PositiveNumber implements ITypeConverter<Integer> {

        @Override
        public Integer convert(String value) {
            int number = Integer.parseInt(value);
            if (number < 1) {
                throw new TypeConversionException("'%s' is not a positive number".formatted(value));
            }
            return number;
        }
    }
}
