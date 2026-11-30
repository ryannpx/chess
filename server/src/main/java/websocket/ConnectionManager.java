package websocket;

import com.google.gson.Gson;
import io.javalin.websocket.WsContext;
import websocket.messages.ServerMessage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionManager {

    private final Map<WsContext, WebsocketConnection> connections =
            new ConcurrentHashMap<>(); //multiple websockets at a time



    private final Gson gson = new Gson();

    public void add(String username, int gameID, WsContext context) {
        connections.put(
                context,
                new WebsocketConnection(username, gameID, context)
        );
    }

    public void remove(WsContext context) {
        connections.remove(context);
    }

    public void removeUsernameVer(String username, int gameID) {
        connections.entrySet().removeIf(entry -> {WebsocketConnection connection = entry.getValue();
            return connection.username().equals(username) && connection.gameID() == gameID;
        });
    }


    public void send(WsContext context, ServerMessage message) {
        context.send(gson.toJson(message));

    }


    public void broadcast(
            int gameID,
            String excludedUsername,
            ServerMessage message
    ) {String json = gson.toJson(message);

        for (WebsocketConnection connection : connections.values()){
            boolean sameGame = connection.gameID() == gameID;
            boolean notExcludedContext = !connection.username().equals(excludedUsername);

            if (sameGame && notExcludedContext) {
                connection.context().send(json);
            }
        }


    }


}
