package client;

import com.google.gson.Gson;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import model.*;
import model.CreateGameResult;
import model.ListGamesResult;


import chess.ChessMove;
import websocket.commands.UserGameCommand;
import websocket.commands.MakeTheMoveCommand;

public class ServerFacade {
    private final String serverUrl;
    private final HttpClient client = HttpClient.newHttpClient();
    private final Gson gson = new Gson();

    private final int port;
    private WebsocketCommunicator websocket;
    private ServerMessageObserver websocketObserver;

    public ServerFacade(int port) {
        this.port = port;
        this.serverUrl = "http://localhost:" + port;
    }

    private <T> T makeRequest(String method, String path, Object body, String authToken, Class<T>
            responseclass) throws ResponseException {
        var builder = HttpRequest.newBuilder(URI.create(serverUrl + path));

        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(gson.toJson(body)));
        }
        if (authToken != null) {
            //auth
            builder.header("authorization", authToken);
        }

        HttpResponse<String> response;

        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException ex) {
            throw new ResponseException(500, "Error, not able to reach the server");

        }
        if (response.statusCode() != 200) {
            var error = gson.fromJson(response.body(), Map.class);
            throw new ResponseException(response.statusCode(), (String) error.get("message"));
        }

        if (responseclass == null) {
            return null;
        }

        return gson.fromJson(response.body(), responseclass);

    }

    public RegisterResult register(String username, String password, String email) throws ResponseException {
        return makeRequest("POST", "/user", new RegisterRequest(username, password, email), null, RegisterResult.class);
    }

    public void clear() throws ResponseException {
        makeRequest("DELETE", "/db", null, null, null);
    }

    public LoginResult login(String username, String password) throws ResponseException {
        return makeRequest("POST", "/session", new LoginRequest(username, password), null, LoginResult.class);

    }

    public void logout(String authToken) throws ResponseException {
        makeRequest("DELETE", "/session", null, authToken, null);
    }

//create list join

    public CreateGameResult createGame(String authToken, String gameName) throws ResponseException {
        return makeRequest("POST", "/game", new CreateGameRequest(gameName), authToken, CreateGameResult.class);
    }


    public ListGamesResult listGames(String authToken) throws ResponseException {
        return makeRequest("GET", "/game", null, authToken, ListGamesResult.class);
    }

    public void joinGame(String authToken, String playerColor, int gameID) throws ResponseException {
        makeRequest("PUT", "/game", new JoinGameRequest(playerColor, gameID), authToken, null);
    }


    public void connectWebSocket(ServerMessageObserver observer) throws ResponseException {
        this.websocketObserver = observer;


        if (websocket == null || !websocket.isOpen()) {
            websocket = new WebsocketCommunicator(port, observer);
        }
    }



    private void sendCommand(UserGameCommand command) throws ResponseException {


        if (websocketObserver == null) {
            throw new ResponseException(500, "Error: WebSocket observer is not configured");
        }

        if (websocket == null || !websocket.isOpen()) {
            websocket = new WebsocketCommunicator(port, websocketObserver);

            if (command.getCommandType() != UserGameCommand.CommandType.CONNECT) {
                websocket.send(new UserGameCommand(UserGameCommand.CommandType.CONNECT, command.getAuthToken(), command.getGameID()));
            }
        }

        websocket.send(command);
    }

    public void connectToGame(String authToken, int gameID) throws ResponseException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID));
    }


    public void makeMove(String authToken, int gameID, ChessMove move) throws ResponseException{
        sendCommand(new MakeTheMoveCommand( authToken, gameID,move ));
    }

    public void leaveTheGame(String authToken, int gameID) throws ResponseException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID));
    }

    public void resignTheGame(String authToken, int gameID) throws ResponseException{
        sendCommand(new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, gameID));
    }
}
