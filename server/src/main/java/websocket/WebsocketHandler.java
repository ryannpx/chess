package websocket;

import dataaccess.GameDAO;
import dataaccess.AuthDAO;

import com.google.gson.Gson;

import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsMessageContext;

import model.AuthData;
import model.GameData;

import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.commands.MakeTheMoveCommand;

import chess.ChessGame;

import static javax.management.remote.JMXConnectorFactory.connect;

public class WebsocketHandler {

    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final ConnectionManager connections;
    private final Gson gson;

    public WebsocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO; // validate tokens and usernames
        this.gameDAO = gameDAO; // load and update games
        this.connections = new ConnectionManager(); //tracks clients connected rn
        this.gson = new Gson();
    }


    public void onMessage(WsMessageContext context) {
        try {
            UserGameCommand command = gson.fromJson(context.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                throw new IllegalArgumentException("Invalid command");
            }


            if (command.getCommandType() == UserGameCommand.CommandType.CONNECT) {
                connect(context, command);

            } else if (command.getCommandType() == UserGameCommand.CommandType.MAKE_MOVE) {
                MakeTheMoveCommand moveCommand =
                        gson.fromJson(context.message(), MakeTheMoveCommand.class);

                makeMove(context, moveCommand);
            } else if (command.getCommandType() == UserGameCommand.CommandType.LEAVE) {
                leave(context, command);
            }
            else if (command.getCommandType() == UserGameCommand.CommandType.RESIGN) {
                resign(context, command);
            }
            else {
                connections.send(
                        context,
                        new ErrorMessage("Error: This command isn't implemented yet")
                );
            }


        } catch (Exception exception) {
            String exceptDetails = exception.getMessage() == null
                    ? "invalid command"
                    : exception.getLocalizedMessage();

            connections.send(
                    context,
                    new ErrorMessage("Error: " + exceptDetails)
            );

        }
    }


    private void connect(WsMessageContext context, UserGameCommand command) throws Exception {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        GameData game = gameDAO.getGame(command.getGameID());


        if (auth == null) {
            throw new IllegalArgumentException("Error: Empty authentication token.");
        }

        if (game == null) {
            throw new IllegalArgumentException("Error: Empty or invalid game.");
        }


        String username = auth.username(); //get username
        String role;

        if (username.equals(game.whiteUsername())) {
            role = "WHITE";
        } else if (username.equals(game.blackUsername())) {
            role = "BLACK";
        } else {
            role = "OBSERVER";
        }


        connections.add(username, game.gameID(), context);
        connections.send(context, new LoadGameMessage(game));


        String notification = role.equals("OBSERVER")
                ? username + " connected as an observer"
                : username + " connected as " + role;
        connections.broadcast(
                game.gameID(),
                username,
                new NotificationMessage(notification)
        );
    }


    private void makeMove(WsMessageContext context, MakeTheMoveCommand command)
            throws Exception {

        // skip for now

        AuthData auth = authDAO.getAuth((command.getAuthToken()));
        GameData game = gameDAO.getGame((command.getGameID()));


        if (auth == null) {
            throw new IllegalArgumentException("Invalid auth token");

        }

        if (game == null) {
            throw new IllegalArgumentException("Invalid game ID");
        }

        if (command.getMove() == null) {
            throw new IllegalArgumentException("Invalid move");

        }


        String username = auth.username();

        boolean isPlayer = username.equals(game.whiteUsername()) ||
                username.equals(game.blackUsername());
        if (!isPlayer) {
            throw new IllegalArgumentException("Observers cannot make moves");
        }



        ChessGame chessGame = game.game();
        ChessGame.TeamColor whoseTurn = chessGame.getTeamTurn();

        if (chessGame.isGameOver() || chessGame.isInStalemate(whoseTurn) ||
                chessGame.isInCheckmate(whoseTurn)){ //game over checkmate and no moves
            throw new IllegalStateException("Sorry, the game is already over.");
        }


        String whoseTurnNow;

        if (whoseTurn == ChessGame.TeamColor.WHITE) {
            whoseTurnNow = game.whiteUsername();
        } else {
            whoseTurnNow = game.blackUsername();
        }


        if (!username.equals(whoseTurnNow)) {
            throw new IllegalArgumentException("You can't move right now, it's not your turn");
        }


        chessGame.makeMove(command.getMove());
        gameDAO.updateGame(game);


        //add boradcast connection
        connections.broadcast(
                game.gameID(),
                null,
                new LoadGameMessage(game)
        );

        connections.broadcast(
                game.gameID(),
                username,
                new NotificationMessage(username + " moved " + command.getMove())
        );

        ChessGame.TeamColor nextTurn = chessGame.getTeamTurn();
        String whoseTurnCurrent;

        if (nextTurn == ChessGame.TeamColor.WHITE) {
            whoseTurnCurrent = game.whiteUsername();
        } else {
            whoseTurnCurrent = game.blackUsername();
        }
        if (chessGame.isInCheckmate(nextTurn)) {
            connections.broadcast(
                    game.gameID(),
                    null,
                    new NotificationMessage(whoseTurnCurrent + " is in checkmate.")

            );
        } else if (chessGame.isInStalemate(nextTurn)) {
            connections.broadcast(
                    game.gameID(),
                    null,
                    new NotificationMessage("the game is ending in stalemate.")

            );
        } else if (chessGame.isInCheck(nextTurn)) {
            connections.broadcast(
                    game.gameID(),
                    null,
                    new NotificationMessage(whoseTurnCurrent + " is in check.")

            );

        }

    }

// leave they exit. color becomes available. game can contiue, websocket is removed
    private void leave(WsMessageContext context, UserGameCommand command)
            throws Exception {
        AuthData auth = authDAO.getAuth(command.getAuthToken());

        if (auth == null) {
            throw new IllegalArgumentException("Invalid authentication token");
        }

        GameData game = gameDAO.getGame(command.getGameID());

        if (game == null) {
            throw new IllegalArgumentException("Invalid game ID");
        }

        String username = auth.username();


        if (username.equals(game.whiteUsername())) {//logged in as white logged out pulls out the user white
            game = new GameData(game.gameID(), null, game.blackUsername(),
                    game.gameName(), game.game());
        }

        else if (username.equals(game.blackUsername())) { //black leaves null
            game = new GameData(game.gameID(), game.whiteUsername(), null,
                    game.gameName(), game.game());
        }


        gameDAO.updateGame(game);


        connections.removeUsernameVer(username, game.gameID()); //remove before broadcast
        connections.broadcast(game.gameID(), null,
                new NotificationMessage(username + " has left the game :("));
    }
//forfeits and ends the game. player is still connected but you cant make moves
        private void resign(WsMessageContext context, UserGameCommand command) throws Exception {
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                throw new IllegalArgumentException("Invalid auth token.");
            }

            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null) {
                throw new IllegalArgumentException("Invalid game ID.");
            }

            String username = auth.username();

            boolean isTheWhitePlayer = username.equals(game.whiteUsername());
            boolean isTheBlackPlayer = username.equals(game.blackUsername());

            if (!isTheBlackPlayer && !isTheWhitePlayer) { //observer
                throw new IllegalArgumentException("Sorry, an observer can't resign.");
            }

            ChessGame chessGame = game.game();
            ChessGame.TeamColor whoseTurn = chessGame.getTeamTurn();
            if (chessGame.isInCheckmate(whoseTurn) || chessGame.isInStalemate(whoseTurn) ||
                    chessGame.isGameOver()){
                throw new IllegalArgumentException("The game is over already.");
            }

            chessGame.setGameOver(true);
            gameDAO.updateGame(game);

            connections.broadcast(game.gameID(), null,
                    new NotificationMessage(username + " resigned the game :( (forfeited)"));


        }

        public void onClose (WsCloseContext context){
            connections.remove(context);
        }
    }

