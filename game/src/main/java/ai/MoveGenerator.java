package ai;

import board.BitBoard;
import board.ChessBoard;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates legal pawn moves for the Two Flags game.
 * Uses bitboard operations for efficient move generation.
 */
public class MoveGenerator {

    /**
     * Represents a move as from-square and to-square indices.
     */
    public static class Move {
        public final int from;
        public final int to;

        public Move(int from, int to) {
            this.from = from;
            this.to = to;
        }

        public String toAlgebraic() {
            return BitBoard.toAlgebraic(from) + BitBoard.toAlgebraic(to);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Move)) return false;
            Move other = (Move) obj;
            return from == other.from && to == other.to;
        }

        @Override
        public int hashCode() {
            return from * 64 + to;
        }

        @Override
        public String toString() {
            return toAlgebraic();
        }
    }

    /**
     * Generate all legal moves for the current side to move.
     * Returns moves ordered for better alpha-beta pruning:
     * captures first, then pushes, then double pushes.
     */
    public static List<Move> generateMoves(BitBoard board) {
        List<Move> moves = new ArrayList<>(32);

        if (board.isWhiteToMove()) {
            generateWhiteMoves(board, moves);
        } else {
            generateBlackMoves(board, moves);
        }

        return moves;
    }

    /**
     * Generate all legal moves for white pawns.
     */
    private static void generateWhiteMoves(BitBoard board, List<Move> moves) {
        long whitePawns = board.getWhitePawns();

        // Captures first (for better move ordering)
        // Captures to the left (northwest)
        long capturesLeft = board.whiteCapturesLeft();
        while (capturesLeft != 0) {
            int to = BitBoard.lsb(capturesLeft);
            int from = to - 7; // reverse the shift
            moves.add(new Move(from, to));
            capturesLeft = BitBoard.popLsb(capturesLeft);
        }

        // Captures to the right (northeast)
        long capturesRight = board.whiteCapturesRight();
        while (capturesRight != 0) {
            int to = BitBoard.lsb(capturesRight);
            int from = to - 9; // reverse the shift
            moves.add(new Move(from, to));
            capturesRight = BitBoard.popLsb(capturesRight);
        }

        // En passant captures
        long epCaptures = board.whiteEnPassant();
        if (epCaptures != 0) {
            int to = board.getEpSquare();
            // Check which pawn(s) can capture
            long leftAttacker = (1L << (to - 7)) & whitePawns & BitBoard.NOT_FILE_H;
            long rightAttacker = (1L << (to - 9)) & whitePawns & BitBoard.NOT_FILE_A;
            if (leftAttacker != 0) {
                moves.add(new Move(to - 7, to));
            }
            if (rightAttacker != 0) {
                moves.add(new Move(to - 9, to));
            }
        }

        // Single pushes
        long singlePushes = board.whiteForwardMoves();
        while (singlePushes != 0) {
            int to = BitBoard.lsb(singlePushes);
            int from = to - 8; // reverse the shift
            moves.add(new Move(from, to));
            singlePushes = BitBoard.popLsb(singlePushes);
        }

        // Double pushes
        long doublePushes = board.whiteDoublePushes();
        while (doublePushes != 0) {
            int to = BitBoard.lsb(doublePushes);
            int from = to - 16; // reverse the double shift
            moves.add(new Move(from, to));
            doublePushes = BitBoard.popLsb(doublePushes);
        }
    }

    /**
     * Generate all legal moves for black pawns.
     */
    private static void generateBlackMoves(BitBoard board, List<Move> moves) {
        long blackPawns = board.getBlackPawns();

        // Captures first (for better move ordering)
        // Captures to the left (southwest for black)
        long capturesLeft = board.blackCapturesLeft();
        while (capturesLeft != 0) {
            int to = BitBoard.lsb(capturesLeft);
            int from = to + 7; // reverse the shift
            moves.add(new Move(from, to));
            capturesLeft = BitBoard.popLsb(capturesLeft);
        }

        // Captures to the right (southeast for black)
        long capturesRight = board.blackCapturesRight();
        while (capturesRight != 0) {
            int to = BitBoard.lsb(capturesRight);
            int from = to + 9; // reverse the shift
            moves.add(new Move(from, to));
            capturesRight = BitBoard.popLsb(capturesRight);
        }

        // En passant captures
        long epCaptures = board.blackEnPassant();
        if (epCaptures != 0) {
            int to = board.getEpSquare();
            // Check which pawn(s) can capture
            long leftAttacker = (1L << (to + 7)) & blackPawns & BitBoard.NOT_FILE_A;
            long rightAttacker = (1L << (to + 9)) & blackPawns & BitBoard.NOT_FILE_H;
            if (leftAttacker != 0) {
                moves.add(new Move(to + 7, to));
            }
            if (rightAttacker != 0) {
                moves.add(new Move(to + 9, to));
            }
        }

        // Single pushes
        long singlePushes = board.blackForwardMoves();
        while (singlePushes != 0) {
            int to = BitBoard.lsb(singlePushes);
            int from = to + 8; // reverse the shift
            moves.add(new Move(from, to));
            singlePushes = BitBoard.popLsb(singlePushes);
        }

        // Double pushes
        long doublePushes = board.blackDoublePushes();
        while (doublePushes != 0) {
            int to = BitBoard.lsb(doublePushes);
            int from = to + 16; // reverse the double shift
            moves.add(new Move(from, to));
            doublePushes = BitBoard.popLsb(doublePushes);
        }
    }

    /**
     * Generate only capture moves (for quiescence search).
     */
    public static List<Move> generateCaptures(BitBoard board) {
        List<Move> moves = new ArrayList<>(16);

        if (board.isWhiteToMove()) {
            long whitePawns = board.getWhitePawns();

            // Captures left
            long capturesLeft = board.whiteCapturesLeft();
            while (capturesLeft != 0) {
                int to = BitBoard.lsb(capturesLeft);
                int from = to - 7;
                moves.add(new Move(from, to));
                capturesLeft = BitBoard.popLsb(capturesLeft);
            }

            // Captures right
            long capturesRight = board.whiteCapturesRight();
            while (capturesRight != 0) {
                int to = BitBoard.lsb(capturesRight);
                int from = to - 9;
                moves.add(new Move(from, to));
                capturesRight = BitBoard.popLsb(capturesRight);
            }

            // En passant
            if (board.getEpSquare() >= 0) {
                int to = board.getEpSquare();
                long leftAttacker = (1L << (to - 7)) & whitePawns & BitBoard.NOT_FILE_H;
                long rightAttacker = (1L << (to - 9)) & whitePawns & BitBoard.NOT_FILE_A;
                if (leftAttacker != 0) moves.add(new Move(to - 7, to));
                if (rightAttacker != 0) moves.add(new Move(to - 9, to));
            }
        } else {
            long blackPawns = board.getBlackPawns();

            // Captures left
            long capturesLeft = board.blackCapturesLeft();
            while (capturesLeft != 0) {
                int to = BitBoard.lsb(capturesLeft);
                int from = to + 7;
                moves.add(new Move(from, to));
                capturesLeft = BitBoard.popLsb(capturesLeft);
            }

            // Captures right
            long capturesRight = board.blackCapturesRight();
            while (capturesRight != 0) {
                int to = BitBoard.lsb(capturesRight);
                int from = to + 9;
                moves.add(new Move(from, to));
                capturesRight = BitBoard.popLsb(capturesRight);
            }

            // En passant
            if (board.getEpSquare() >= 0) {
                int to = board.getEpSquare();
                long leftAttacker = (1L << (to + 7)) & blackPawns & BitBoard.NOT_FILE_A;
                long rightAttacker = (1L << (to + 9)) & blackPawns & BitBoard.NOT_FILE_H;
                if (leftAttacker != 0) moves.add(new Move(to + 7, to));
                if (rightAttacker != 0) moves.add(new Move(to + 9, to));
            }
        }

        return moves;
    }

    /**
     * Check if a move is a capture.
     */
    public static boolean isCapture(BitBoard board, Move move) {
        long toMask = 1L << move.to;
        if (board.isWhiteToMove()) {
            return (board.getBlackPawns() & toMask) != 0 || move.to == board.getEpSquare();
        } else {
            return (board.getWhitePawns() & toMask) != 0 || move.to == board.getEpSquare();
        }
    }

    /**
     * Count total number of legal moves (without generating list).
     */
    public static int countMoves(BitBoard board) {
        if (board.isWhiteToMove()) {
            return BitBoard.popCount(board.whiteForwardMoves())
                 + BitBoard.popCount(board.whiteDoublePushes())
                 + BitBoard.popCount(board.whiteCapturesLeft())
                 + BitBoard.popCount(board.whiteCapturesRight())
                 + BitBoard.popCount(board.whiteEnPassant());
        } else {
            return BitBoard.popCount(board.blackForwardMoves())
                 + BitBoard.popCount(board.blackDoublePushes())
                 + BitBoard.popCount(board.blackCapturesLeft())
                 + BitBoard.popCount(board.blackCapturesRight())
                 + BitBoard.popCount(board.blackEnPassant());
        }
    }
    public static boolean isValidMove(ChessBoard board, String moveStr) {
        java.util.List<MoveGenerator.Move> legalMoves = MoveGenerator.generateMoves(board.getBitBoard());

        for (MoveGenerator.Move move : legalMoves) {
            if (move.toAlgebraic().equals(moveStr)) {
                return true;
            }
        }
        return false;
    }
}
