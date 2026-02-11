package ai;

import board.BitBoard;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;

/**
 * Minimax search with alpha-beta pruning for Two Flags chess.
 * Features:
 * - Iterative deepening
 * - Transposition table
 * - Move ordering
 * - Time management
 * - Quiescence search
 */
public class MiniMaxSearch {

    private final TranspositionTable transTable;
    private final Evaluator evaluator;

    // Search control
    private long startTime;
    private long timeLimit;
    private volatile boolean abortSearch;
    private int searchAge;  // Incremented each search for TT aging

    // Statistics
    private long nodesSearched;
    private int currentDepth;
    private MoveGenerator.Move bestMoveFound;
    private int bestScoreFound;

    // Quiescence search depth limit
    private static final int MAX_QUIESCENCE_DEPTH = 6;

    public MiniMaxSearch() {
        this.transTable = new TranspositionTable();
        this.evaluator = new Evaluator();
        this.searchAge = 0;
    }

    public MiniMaxSearch(TranspositionTable transTable) {
        this.transTable = transTable;
        this.evaluator = new Evaluator();
        this.searchAge = 0;
    }

    /**
     * Search for the best move with iterative deepening.
     *
     * @param board Current position
     * @param maxDepth Maximum depth to search
     * @param timeLimitMs Time limit in milliseconds
     * @return Best move found
     */
    public MoveGenerator.Move search(BitBoard board, int maxDepth, long timeLimitMs) {
        this.startTime = System.currentTimeMillis();
        this.timeLimit = timeLimitMs;
        this.abortSearch = false;
        this.nodesSearched = 0;
        this.searchAge++;
        this.bestMoveFound = null;
        this.bestScoreFound = 0;

        long hash = ZobristHash.computeHash(board);
        boolean maximizing = board.isWhiteToMove();

        MoveGenerator.Move lastCompletedBestMove = null;
        int lastCompletedScore = 0;

        // Iterative deepening
        for (int depth = 1; depth <= maxDepth; depth++) {
            currentDepth = depth;

            int score = alphaBeta(board, hash, depth, -Evaluator.INFINITY, Evaluator.INFINITY, maximizing);

            // Check if search was aborted
            if (abortSearch) {
                break;
            }

            // Store completed search results
            lastCompletedBestMove = bestMoveFound;
            lastCompletedScore = score;

            // Print search info
            long elapsed = System.currentTimeMillis() - startTime;
            System.err.printf("depth %d: score=%d move=%s nodes=%d time=%dms%n",
                    depth, score,
                    bestMoveFound != null ? bestMoveFound.toAlgebraic() : "none",
                    nodesSearched, elapsed);

            // Early termination if we found a winning move
            if (Math.abs(score) >= Evaluator.MATE_SCORE - 100) {
                break;
            }

            // Check if we have enough time for next iteration
            elapsed = System.currentTimeMillis() - startTime;
            if (elapsed > timeLimit * 0.6) {
                break; // Don't start new iteration if we've used 60% of time
            }
        }

        // Return the best move from the last completed iteration
        return lastCompletedBestMove != null ? lastCompletedBestMove : bestMoveFound;
    }

    /**
     * Alpha-beta search.
     */
    private int alphaBeta(BitBoard board, long hash, int depth, int alpha, int beta, boolean maximizing) {
        nodesSearched++;

        // Check time limit periodically
        if ((nodesSearched & 0xFFF) == 0) { // Every 4096 nodes
            if (System.currentTimeMillis() - startTime > timeLimit) {
                abortSearch = true;
                return 0;
            }
        }

        if (abortSearch) {
            return 0;
        }

        // Check for terminal position
        int winStatus = board.checkWinStatus();
        if (winStatus != 0) {
            return winStatus > 0 ? Evaluator.MATE_SCORE - (100 - depth) : -Evaluator.MATE_SCORE + (100 - depth);
        }

        // Probe transposition table
        TranspositionTable.TTEntry ttEntry = transTable.probe(hash);
        MoveGenerator.Move ttMove = null;

        if (ttEntry != null) {
            ttMove = ttEntry.getMove();

            if (ttEntry.depth >= depth) {
                if (ttEntry.flag == TranspositionTable.EXACT) {
                    // Update best move if at root
                    if (depth == currentDepth && ttMove != null) {
                        bestMoveFound = ttMove;
                        bestScoreFound = ttEntry.score;
                    }
                    return ttEntry.score;
                } else if (ttEntry.flag == TranspositionTable.LOWER_BOUND) {
                    alpha = Math.max(alpha, ttEntry.score);
                } else if (ttEntry.flag == TranspositionTable.UPPER_BOUND) {
                    beta = Math.min(beta, ttEntry.score);
                }

                if (alpha >= beta) {
                    return ttEntry.score;
                }
            }
        }

        // Leaf node - use quiescence search
        if (depth <= 0) {
            return quiescence(board, alpha, beta, maximizing, 0);
        }

        // Generate and order moves
        List<MoveGenerator.Move> moves = MoveGenerator.generateMoves(board);

        if (moves.isEmpty()) {
            // No moves = stalemate = loss for current player
            return maximizing ? -Evaluator.MATE_SCORE + (100 - depth) : Evaluator.MATE_SCORE - (100 - depth);
        }

        // Move ordering
        orderMoves(board, moves, ttMove);

        MoveGenerator.Move bestMove = null;
        int bestScore = maximizing ? -Evaluator.INFINITY : Evaluator.INFINITY;
        int ttFlag = TranspositionTable.UPPER_BOUND;

        for (MoveGenerator.Move move : moves) {
            // Make move
            BitBoard child = board.copy();
            int oldEp = child.getEpSquare();
            child.applyMove(move.from, move.to);

            // Calculate new hash incrementally
            int capturedSquare = -1;
            long toMask = 1L << move.to;
            if (maximizing) {
                if ((board.getBlackPawns() & toMask) != 0) {
                    capturedSquare = move.to;
                } else if (move.to == board.getEpSquare()) {
                    capturedSquare = move.to - 8;
                }
            } else {
                if ((board.getWhitePawns() & toMask) != 0) {
                    capturedSquare = move.to;
                } else if (move.to == board.getEpSquare()) {
                    capturedSquare = move.to + 8;
                }
            }

            long childHash = ZobristHash.updateHash(hash, move.from, move.to,
                    maximizing, capturedSquare, oldEp, child.getEpSquare());

            // Recurse
            int score = alphaBeta(child, childHash, depth - 1, alpha, beta, !maximizing);

            if (abortSearch) {
                return 0;
            }

            if (maximizing) {
                if (score > bestScore) {
                    bestScore = score;
                    bestMove = move;

                    if (depth == currentDepth) {
                        bestMoveFound = move;
                        bestScoreFound = score;
                    }
                }
                if (score > alpha) {
                    alpha = score;
                    ttFlag = TranspositionTable.EXACT;
                }
            } else {
                if (score < bestScore) {
                    bestScore = score;
                    bestMove = move;

                    if (depth == currentDepth) {
                        bestMoveFound = move;
                        bestScoreFound = score;
                    }
                }
                if (score < beta) {
                    beta = score;
                    ttFlag = TranspositionTable.EXACT;
                }
            }

            // Alpha-beta cutoff
            if (alpha >= beta) {
                ttFlag = TranspositionTable.LOWER_BOUND;
                break;
            }
        }

        // Store in transposition table
        transTable.store(hash, depth, bestScore, ttFlag, bestMove, searchAge);

        return bestScore;
    }

    /**
     * Quiescence search - only search captures to avoid horizon effect.
     */
    private int quiescence(BitBoard board, int alpha, int beta, boolean maximizing, int qDepth) {
        nodesSearched++;

        // Check terminal
        int winStatus = board.checkWinStatus();
        if (winStatus != 0) {
            return winStatus > 0 ? Evaluator.MATE_SCORE : -Evaluator.MATE_SCORE;
        }

        // Stand-pat score
        int standPat = evaluator.evaluate(board);

        if (qDepth >= MAX_QUIESCENCE_DEPTH) {
            return standPat;
        }

        if (maximizing) {
            if (standPat >= beta) {
                return beta;
            }
            if (standPat > alpha) {
                alpha = standPat;
            }
        } else {
            if (standPat <= alpha) {
                return alpha;
            }
            if (standPat < beta) {
                beta = standPat;
            }
        }

        // Generate only captures
        List<MoveGenerator.Move> captures = MoveGenerator.generateCaptures(board);

        if (captures.isEmpty()) {
            return standPat;
        }

        for (MoveGenerator.Move move : captures) {
            BitBoard child = board.copy();
            child.applyMove(move.from, move.to);

            int score = quiescence(child, alpha, beta, !maximizing, qDepth + 1);

            if (maximizing) {
                if (score > alpha) {
                    alpha = score;
                }
                if (alpha >= beta) {
                    break;
                }
            } else {
                if (score < beta) {
                    beta = score;
                }
                if (alpha >= beta) {
                    break;
                }
            }
        }

        return maximizing ? alpha : beta;
    }

    /**
     * Order moves for better alpha-beta pruning.
     * TT move first, then captures, then pushes ordered by advancement.
     */
    private void orderMoves(BitBoard board, List<MoveGenerator.Move> moves, MoveGenerator.Move ttMove) {
        // Score each move
        List<ScoredMove> scoredMoves = new ArrayList<>(moves.size());

        for (MoveGenerator.Move move : moves) {
            int score = 0;

            // TT move gets highest priority
            if (ttMove != null && move.equals(ttMove)) {
                score = 10000;
            } else {
                score = evaluator.evaluateMove(board, move);
            }

            scoredMoves.add(new ScoredMove(move, score));
        }

        // Sort by score descending
        scoredMoves.sort((a, b) -> b.score - a.score);

        // Replace moves list with sorted moves
        moves.clear();
        for (ScoredMove sm : scoredMoves) {
            moves.add(sm.move);
        }
    }

    private static class ScoredMove {
        final MoveGenerator.Move move;
        final int score;

        ScoredMove(MoveGenerator.Move move, int score) {
            this.move = move;
            this.score = score;
        }
    }

    // ============ Accessors ============

    public long getNodesSearched() {
        return nodesSearched;
    }

    public int getCurrentDepth() {
        return currentDepth;
    }

    public MoveGenerator.Move getBestMove() {
        return bestMoveFound;
    }

    public int getBestScore() {
        return bestScoreFound;
    }

    public TranspositionTable getTransTable() {
        return transTable;
    }

    public void clearTransTable() {
        transTable.clear();
    }

    /**
     * Abort the currently running search from an external thread.
     * The search will stop at the next node check (within ~4096 nodes).
     */
    public void abort() {
        this.abortSearch = true;
    }
}
