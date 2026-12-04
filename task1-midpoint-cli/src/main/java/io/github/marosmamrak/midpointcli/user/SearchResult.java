package io.github.marosmamrak.midpointcli.user;

import java.util.List;

public record SearchResult(List<User> users, boolean moreUsersMatch) {

    public SearchResult {
        users = List.copyOf(users);
    }
}
