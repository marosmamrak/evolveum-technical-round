package io.github.marosmamrak.midpointcli.midpoint;

import io.github.marosmamrak.midpointcli.user.ProblemListener;
import io.github.marosmamrak.midpointcli.user.SearchResult;
import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import io.github.marosmamrak.midpointcli.user.UserDirectory;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException.UserNotFound;
import java.util.List;
import java.util.Map;

public final class MidpointUserDirectory implements UserDirectory {

    private final MidpointRestClient rest;

    private MidpointUserDirectory(MidpointRestClient rest) {
        this.rest = rest;
    }

    public static UserDirectory create(String midpointUrl, String username, String password,
                                       ProblemListener problems) {
        return new MidpointUserDirectory(new MidpointRestClient(midpointUrl, username, password, problems));
    }

    @Override
    public SearchResult search(String text, int limit) {
        List<User> found = query(UserQuery.containing(text, limit + 1));
        boolean moreUsersMatch = found.size() > limit;
        return new SearchResult(found.stream().limit(limit).toList(), moreUsersMatch);
    }

    @Override
    public User get(String nameOrOid) {
        return query(UserQuery.byNameOrOid(nameOrOid)).stream()
                .findFirst()
                .orElseThrow(() -> new UserNotFound("No user with username or OID '%s'".formatted(nameOrOid)));
    }

    @Override
    public void update(String oid, Map<UserAttribute, String> newValues) {
        rest.patch("users/" + oid, UserJson.modification(newValues));
    }

    private List<User> query(UserQuery query) {
        return UserJson.users(rest.post("users/search", query.requestBody()));
    }
}
