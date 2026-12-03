package ui;

import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

import static ui.EscapeSequences.*;

public class Board {
    public static String print(
            ChessBoard board,
            ChessGame.TeamColor perspective
    ) {
        return print(
                board,
                perspective,
                null,
                List.of()
        );
    }



    private static String header(int colStart, int colEnd, int colStep) {
        var line = new StringBuilder("    ");
        for (int col = colStart; colStep > 0 ? col <= colEnd : col >= colEnd; col += colStep) {
            line.append(" ").append((char) ('a' + col - 1)).append(" ");
        }
        return line.append("\n").toString();
    }


    private static String pieceString(ChessPiece piece) {
        if (piece == null) {
            return EMPTY;
        }


        boolean white = piece.getTeamColor() == ChessGame.TeamColor.WHITE;
        // Force colors so dark terminals don't make white/black unicode look swapped
        String color = white ? SET_TEXT_COLOR_RED : SET_TEXT_COLOR_BLUE;
        String symbol = switch (piece.getPieceType()) {
            case KING -> white ? WHITE_KING : BLACK_KING;
            case QUEEN -> white ? WHITE_QUEEN : BLACK_QUEEN;
            case BISHOP -> white ? WHITE_BISHOP : BLACK_BISHOP;
            case KNIGHT -> white ? WHITE_KNIGHT : BLACK_KNIGHT;
            case ROOK -> white ? WHITE_ROOK : BLACK_ROOK;
            case PAWN -> white ? WHITE_PAWN : BLACK_PAWN;
        };
        return color + symbol + RESET_TEXT_COLOR;
    }
}
