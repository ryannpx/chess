package ui;

import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

import java.util.Collection;
import java.util.List;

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

    public static String print(ChessBoard board,
                               ChessGame.TeamColor perspective, ChessPosition selectedPosition,
                               Collection<ChessPosition> legalPositions) {
        var output = new StringBuilder();



        boolean whiteView =
                perspective == ChessGame.TeamColor.WHITE;

        int rowStart = whiteView ? 8 : 1;
        int rowEnd = whiteView ? 1 : 8;
        int rowStep = whiteView ? -1 : 1;
        int colStart = whiteView ? 1 : 8;
        int colEnd = whiteView ? 8 : 1;
        int colStep = whiteView ? 1 : -1;



        output.append(header(colStart, colEnd, colStep));

        for (int row = rowStart; whiteView ? row >= rowEnd :
                row <= rowEnd; row += rowStep) {
            output.append(" ").append(row).append(" ");


            for (int col = colStart; whiteView ?
                    col <= colEnd : col >= colEnd; col += colStep) {

                ChessPosition position =
                        new ChessPosition(row, col);


                boolean lighterColor = (row + col) % 2 != 0;
                String background;


                if (position.equals(selectedPosition)) {
                    background = SET_BG_COLOR_MAGENTA;

                } else if (legalPositions.contains(position)) {
                    background = SET_BG_COLOR_GREEN;

                } else {
                    background = lighterColor
                            ? SET_BG_COLOR_LIGHT_BROWN

                            : SET_BG_COLOR_DARK_BROWN;
                }

                ChessPiece piece = board.getPiece(position);

                output.append(background)
                        .append(pieceString(piece))
                        .append(RESET_BG_COLOR);
            }

            output.append(" ").append(row).append("\n");
        }


        output.append(header(colStart, colEnd, colStep));
        output.append(RESET_TEXT_COLOR);

        return output.toString();
    }

    private static String header(int colStart, int colEnd, int colStep) {
        var line = new StringBuilder("   ");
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
        String color = white ? SET_TEXT_COLOR_LIGHT_GREY : SET_TEXT_COLOR_DARK_GREY;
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
