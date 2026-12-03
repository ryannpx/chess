package server;

import com.google.gson.Gson;
import dataaccess.*;

import dataaccess.sql.MySQLAuthDAO;
import dataaccess.sql.MySQLGameDAO;
import dataaccess.sql.MySQLUserDAO;


import handler.*;
import io.javalin.*;
import io.javalin.http.Context;


import service.*;
import java.util.Map;

import websocket.WebsocketHandler;

public class Server {

    private final Javalin javalin;


    public Server() {
        javalin = Javalin.create(config -> config.staticFiles.add("web"));
        UserDAO userDAO;
        AuthDAO authDAO;
        GameDAO gameDAO;

        try {
        userDAO = new MySQLUserDAO();
        authDAO = new MySQLAuthDAO();
        gameDAO = new MySQLGameDAO();
        } catch (DataAccessException ex) {
            throw new RuntimeException("Unable to start server: " + ex.getMessage(), ex);
        }//handle it in try catch


        UserHandler userHandler = new UserHandler(new UserService(userDAO, authDAO));
        GameHandler gameHandler = new GameHandler(new GameService(gameDAO, authDAO));
        ClearHandler clearHandler = new ClearHandler(new ClearService(userDAO, authDAO, gameDAO));

        WebsocketHandler websocketHandler = new WebsocketHandler(authDAO, gameDAO);

        javalin.delete("/db", clearHandler::clear);
        javalin.post("/user", userHandler::register);
        javalin.post("/session", userHandler::login);
        javalin.delete("/session", userHandler::logout);
        javalin.get("/game", gameHandler::listGames);
        javalin.post("/game", gameHandler::createGame);
        javalin.put("/game", gameHandler::joinGame);

        javalin.ws("/ws", ws -> {
            ws.onConnect(context -> context.enableAutomaticPings());
            ws.onMessage(websocketHandler::onMessage);
            ws.onClose(websocketHandler::onClose);
        });//sends the events

        javalin.exception(BadRequestException.class, (e, ctx) -> sendError(ctx, 400, e.getMessage()));
        javalin.exception(UnauthorizedException.class, (e, ctx) -> sendError(ctx, 401, e.getMessage()));
        javalin.exception(AlreadyTakenException.class, (e, ctx) -> sendError(ctx, 403, e.getMessage()));
        javalin.exception(Exception.class, (e, ctx) -> sendError(ctx, 500, "Error: " + e.getMessage()));
    }

    private void sendError(Context ctx, int status, String message) {
        ctx.status(status).result(new Gson().toJson(Map.of("message", message)));
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
