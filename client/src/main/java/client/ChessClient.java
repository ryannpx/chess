package client;

//import;

import chess.ChessGame;
import model.GameData;
import ui.Board;

import java.util.Arrays;
import java.util.Locale;


import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;


public class ChessClient implements ServerMessageObserver {
    private final ServerFacade facade;
    private State state = State.SIGNEDOUT;
    private String authToken = null;
    private String username = null;

    private GameData currentGame;
    private int currentGameID;
    private ChessGame.TeamColor perspective = ChessGame.TeamColor.WHITE;

    private final java.util.ArrayList<Integer> gameIDs = new java.util.ArrayList<>();

    public ChessClient(int port) {
        facade = new ServerFacade(port);



    }

    public State getState() {
        return state;
    }

    public String eval(String input) {
        try {
            var tokens = input.split("\\s+");
            var command = (tokens.length > 0) ? tokens[0].toLowerCase() : "help";
            var params = Arrays.copyOfRange(tokens, 1, tokens.length);



            return switch (state) {
                case SIGNEDOUT -> switch (command) {
                    case "register" -> register(params);
                    case "login" -> login(params);
                    case "quit" -> "quit";
                    default -> help();
                };


                //create list play observe
                case SIGNEDIN -> switch (command) {
                    case "logout" -> logout();
                    case "create" -> createGame(params);
                    case "list" -> listGames();
                   case "play" -> playGame(params);
                    case "observe" -> observeGame(params);
                    case "quit" -> "quit";
                    default -> help();
                };

                case GAMEPLAY -> switch(command){
                    case "help" -> gameplayHelp();
                    case "move" -> movePiece(params);
                    case "highlight" -> highlightPossibleMoves(params);
                    case "redraw" -> redraw();
                    case "leave" -> leaveGameplay();
                    case "resign" -> resignGameplay(params);

                    default -> gameplayHelp();
                };
            };


        } catch (ResponseException ex) {
            return ex.getMessage();
        }
    }

        private String help () {
            if (state == State.SIGNEDOUT) {
                return """
                        register <USERNAME> <PASSWORD> <EMAIL> - create an account
                        login <USERNAME> <PASSWORD> - sign in
                        help - show this help
                        quit - exit
                        """;
            }
            return """
                    create <NAME> - create a game
                    list - list games
                    play <#> <WHITE|BLACK> - join a game
                    observe <#> - observe a game
                    logout - sign out
                    help - show this help
                    quit - exit
                    """;
        }

        private String gameplayHelp() {//promotion is optional only when u get to the end, and promotion pieces are queen rook bishop or knigh
            return """
                help - show the gameplay commands
                redraw - show the chess board
                move <START> <END> [PROMOTION] - move a piece 
                highlight <POSITION> - highlight the legal moves
                leave - leave the game
                resign - forfeit the game
                """;
        }


        private String register (String[]params) throws ResponseException {
            if (params.length != 3) {
                return "Expected: register <USERNAME> <PASSWORD> <EMAIL>\n";
            }


            var result = facade.register(params[0], params[1], params[2]);

            state = State.SIGNEDIN;
            authToken = result.authToken();
            username = result.username();


            return "Registered + logged in as " + username + "\n";

        }



        private String login (String[]params) throws ResponseException {
            if (params.length != 2) {
                return "Expected: login <USERNAME> <PASSWORD>\n";
            }


            var result = facade.login(params[0], params[1]);

            state = State.SIGNEDIN;
            authToken = result.authToken();
            username = result.username();


            return "Logged in as " + username + "\n";
        }



        private String logout () throws ResponseException {
            facade.logout(authToken);
            state = State.SIGNEDOUT;

            authToken = null;
            username = null;


            return "Logged out\n";
        }


    private String createGame(String[] params) throws ResponseException {
        if (params.length != 1) {
            return "Expected: create <NAME>\n";
        }

        facade.createGame(authToken, params[0]);


        return "Created game: " + params[0] + "\n";
    }



    private String listGames() throws ResponseException {
        var result = facade.listGames(authToken);

        gameIDs.clear();

        var output = new StringBuilder();
        int i = 1;


        for (var game : result.games()) {
            gameIDs.add(game.gameID());
            String white = game.whiteUsername() != null ? game.whiteUsername() : "(empty)";
            String black = game.blackUsername() != null ? game.blackUsername() : "(empty)";
            output.append(i).append(". ").append(game.gameName())
                    .append("  White: ").append(white)
                    .append("  Black: ").append(black).append("\n");
            i++;
        }
        if (i == 1) {
            return "No games\n";
        }

        return output.toString();
    }

    private String playGame(String[] params) throws ResponseException {
        if (params.length != 2) {
            return "Expected: play <#> <WHITE | BLACK>\n";
        }

        int listNum;

        try{
            listNum = Integer.parseInt(params[0]);
        }
        catch (NumberFormatException ex) {
            return "Game number must be a number\n";
        }

        if (listNum <1 || listNum > gameIDs.size()) {
            return "This is not a valid game number. Check the list first.\n";

        }

        String color = params[1].toUpperCase();

        if (!color.equals("WHITE") && !color.equals("BLACK")){
            return "Color has to be WHITE or BLACK\n";
        }

        currentGameID = gameIDs.get(listNum - 1);
        facade.joinGame(authToken, color, currentGameID);

        this.perspective = color.equals("WHITE")
                ? ChessGame.TeamColor.WHITE
                : ChessGame.TeamColor.BLACK;

        facade.connectWebSocket(this);
        facade.connectToGame(authToken, currentGameID);
        state = State.GAMEPLAY;

        return "Joined game #" + listNum + " as " + color + "\n";


    }
//parse thru
    private String movePiece(String[] params) throws ResponseException {
        if (params.length < 2 || params.length > 3) {
            return moveFormatInstructions();
        }

        try {
            ChessPosition start = parsePosition(params[0]);
            ChessPosition end = parsePosition(params[1]);

            ChessPiece.PieceType promotion = null;

            if (params.length == 3) {
                promotion = ChessPiece.PieceType.valueOf(params[2].toUpperCase());
                if (promotion == ChessPiece.PieceType.KING || promotion == ChessPiece.PieceType.PAWN) {
                    return moveFormatInstructions();
                }
            }

            ChessMove move = new ChessMove(start, end, promotion);

            facade.makeMove(authToken, currentGameID, move);
            return "Move requested\n"; //requested because it will send it even if observer
        }

        catch(IllegalArgumentException exception){
                return moveFormatInstructions();
            }

        }


        private ChessPosition parsePosition(String text) {

            if (text.length() != 2) {
                throw new IllegalArgumentException();
            }

            char columnCharacter = Character.toLowerCase(text.charAt(0));
            char rowCharacter = text.charAt(1);



            if (columnCharacter < 'a' || columnCharacter > 'h' || rowCharacter < '1' || rowCharacter > '8') {
                throw new IllegalArgumentException();
            }

            int column = columnCharacter - 'a' + 1;
            int row = rowCharacter - '0';

            return new ChessPosition(row, column);
        }


     private String highlightPossibleMoves(String[] params){
        if (params.length !=1) {
            return "Expected: highlight <POSITION>\n";
        }

        if (currentGame == null) {
            return "The board hasn't been loaded yet.";
        }


         try {
             ChessPosition selected = parsePosition(params[0]);
             var validMoves = currentGame.game().validMoves(selected);


             if (validMoves == null) {
                 return "There is no piece at that position\n";
             }

             var legalPositions = validMoves.stream().map(ChessMove::getEndPosition).toList();


             return Board.print(currentGame.game().getBoard(), perspective, selected, legalPositions);

         }
         catch (IllegalArgumentException exception) {
             return "Expected: highlight <POSITION>\n";
         }


     }

    private String moveFormatInstructions() {
        return """
            Expected: move <START> <END> [PROMOTION]
            Example: move e2 e4
            Promotion options: QUEEN, ROOK, BISHOP, or KNIGHT
            """;
    }






    private String redraw() {
        if (currentGame == null) {
            return "The board hasn't been loaded in yet.\n";
        }

        return Board.print(currentGame.game().getBoard(),perspective);

    }

    private String leaveGameplay()throws ResponseException{
        facade.leaveTheGame(authToken, currentGameID);

        state = State.SIGNEDIN;
        currentGame = null;
        currentGameID = 0;

        return "Left the game\n";
    }

    private String resignGameplay(String[] params) throws ResponseException {
        if (params.length !=1 || !params[0].equalsIgnoreCase("yes")){
            return "Type 'resign yes' to confirm you want to resign.\n";
        }

        facade.resignTheGame(authToken,currentGameID);
        return "Resignation sent\n";
    }





    private String observeGame(String[] params) throws ResponseException { //observers dont use http endpoint
        if (params.length != 1) {
            return "Expected: observe <#>\n";
        }

        int listNum;


        try {
            listNum = Integer.parseInt(params[0]);
        } catch (NumberFormatException ex) {
            return "Game number must be a number\n";
        }


        if (listNum < 1 || listNum > gameIDs.size()) {
            return "This is not a valid game number. Check the list first.\n";
        }


        currentGameID = gameIDs.get(listNum - 1);
        this.perspective = ChessGame.TeamColor.WHITE;

        facade.connectWebSocket(this);
        facade.connectToGame(authToken, currentGameID);

        state = State.GAMEPLAY;

        return "Observing game " + listNum + "\n";
    }



// run server first, then client
@Override
public void notify(ServerMessage message) {
    switch (message.getServerMessageType()) {
        case LOAD_GAME -> {
            LoadGameMessage loadMessage =
                    (LoadGameMessage) message;
            currentGame = loadMessage.getGame();
            System.out.print(
                    "\n" + Board.print(
                            currentGame.game().getBoard(),
                            perspective
                    )
            );
        }
        case ERROR -> {
            ErrorMessage errorMessage =
                    (ErrorMessage) message;
            System.out.println(
                    "\n" + errorMessage.getErrorMessage()
            );
        }
        case NOTIFICATION -> {
            NotificationMessage notificationMessage =
                    (NotificationMessage) message;
            System.out.println(
                    "\n" + notificationMessage.getMessage()
            );
        }
    }
    System.out.print("\n[" + state + "] >>> ");
}


}
