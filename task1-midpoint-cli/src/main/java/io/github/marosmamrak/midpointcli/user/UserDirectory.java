package io.github.marosmamrak.midpointcli.user;

import io.github.marosmamrak.midpointcli.user.UserDirectoryException.UserNotFound;
import java.util.Map;

public interface UserDirectory {

    SearchResult search(String text, int limit);

    User get(String nameOrOid) throws UserNotFound;

    void update(String oid, Map<UserAttribute, String> newValues);
}
