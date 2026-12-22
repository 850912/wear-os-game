package com.example.wearboardgames

import android.content.Context

/**
 * Central game-mode to View factory extracted from MainActivity so adding or testing
 * routes stays decoupled from Compose navigation.
 */
internal object GameViewRegistry {
    fun create(context: Context, mode: Int): BaseGameView = when {
        TetrisView.supportsMode(mode) -> TetrisView(context)
        SnakeView.supportsMode(mode) -> SnakeView(context)
        FlappyView.supportsMode(mode) -> FlappyView(context)
        RunnerView.supportsMode(mode) -> RunnerView(context)
        PongView.supportsMode(mode) -> PongView(context)
        BreakoutView.supportsMode(mode) -> BreakoutView(context)
        BounceView.supportsMode(mode) -> BounceView(context)
        PinballView.supportsMode(mode) -> PinballView(context)
        LaneDodgeView.supportsMode(mode) -> LaneDodgeView(context)
        StackView.supportsMode(mode) -> StackView(context)
        OrbitRunnerView.supportsMode(mode) -> OrbitRunnerView(context)
        PulseRingView.supportsMode(mode) -> PulseRingView(context)
        DialDefendView.supportsMode(mode) -> DialDefendView(context)
        ColorCodeView.supportsMode(mode) -> ColorCodeView(context)
        ClockDefenseView.supportsMode(mode) -> ClockDefenseView(context)
        KnifeHitView.supportsMode(mode) -> KnifeHitView(context)
        PopStarView.supportsMode(mode) -> PopStarView(context)
        SchulteView.supportsMode(mode) -> SchulteView(context)
        DotsBoxesView.supportsMode(mode) -> DotsBoxesView(context)
        SpaceShooterView.supportsMode(mode) -> SpaceShooterView(context)
        StroopView.supportsMode(mode) -> StroopView(context)
        NonogramView.supportsMode(mode) -> NonogramView(context)
        StarCatcherView.supportsMode(mode) -> StarCatcherView(context)
        Match3View.supportsMode(mode) -> Match3View(context)
        FruitSliceView.supportsMode(mode) -> FruitSliceView(context)
        GoldMinerView.supportsMode(mode) -> GoldMinerView(context)
        NeonMergeView.supportsMode(mode) -> NeonMergeView(context)
        SafeCrackerView.supportsMode(mode) -> SafeCrackerView(context)
        SimonView.supportsMode(mode) -> SimonView(context)
        XiangqiView.supportsMode(mode) -> XiangqiView(context)
        ChessView.supportsMode(mode) -> ChessView(context)
        Game2048View.supportsMode(mode) -> Game2048View(context)
        GomokuView.supportsMode(mode) -> GomokuView(context)
        Connect4View.supportsMode(mode) -> Connect4View(context)
        ReversiView.supportsMode(mode) -> ReversiView(context)
        SudokuView.supportsMode(mode) -> SudokuView(context)
        MinesView.supportsMode(mode) -> MinesView(context)
        MazeView.supportsMode(mode) -> MazeView(context)
        SokobanView.supportsMode(mode) -> SokobanView(context)
        ClassicMiniGameView.supportsMode(mode) -> ClassicMiniGameView(context)
        else -> error("Unsupported game mode: $mode")
    }

    /** Returns how many registered game views claim support for [mode] (verified by unit tests). */
    fun routeMatchCount(mode: Int): Int = listOf(
        TetrisView.supportsMode(mode),
        SnakeView.supportsMode(mode),
        FlappyView.supportsMode(mode),
        RunnerView.supportsMode(mode),
        PongView.supportsMode(mode),
        BreakoutView.supportsMode(mode),
        BounceView.supportsMode(mode),
        PinballView.supportsMode(mode),
        LaneDodgeView.supportsMode(mode),
        StackView.supportsMode(mode),
        OrbitRunnerView.supportsMode(mode),
        PulseRingView.supportsMode(mode),
        DialDefendView.supportsMode(mode),
        ColorCodeView.supportsMode(mode),
        ClockDefenseView.supportsMode(mode),
        KnifeHitView.supportsMode(mode),
        PopStarView.supportsMode(mode),
        SchulteView.supportsMode(mode),
        DotsBoxesView.supportsMode(mode),
        SpaceShooterView.supportsMode(mode),
        StroopView.supportsMode(mode),
        NonogramView.supportsMode(mode),
        StarCatcherView.supportsMode(mode),
        Match3View.supportsMode(mode),
        FruitSliceView.supportsMode(mode),
        GoldMinerView.supportsMode(mode),
        NeonMergeView.supportsMode(mode),
        SafeCrackerView.supportsMode(mode),
        SimonView.supportsMode(mode),
        Game2048View.supportsMode(mode),
        XiangqiView.supportsMode(mode),
        ChessView.supportsMode(mode),
        GomokuView.supportsMode(mode),
        Connect4View.supportsMode(mode),
        ReversiView.supportsMode(mode),
        SudokuView.supportsMode(mode),
        MinesView.supportsMode(mode),
        MazeView.supportsMode(mode),
        SokobanView.supportsMode(mode),
        ClassicMiniGameView.supportsMode(mode),
    ).count { it }
}
