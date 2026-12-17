using System.Numerics;

static class Checks
{
    static void Check(bool ok, string name)
    {
        if (!ok) throw new Exception(name);
    }
    static void Invalid(Action action)
    {
        try { action(); } catch (ArgumentException) { return; }
        throw new Exception("Expected invalid placement");
    }
    public static void Run()
    {
        var dot = new Piece("1");
        var rule = new Rules();
        State Place(ulong b, int combo = 0, int miss = 0) => Game.Put(new(b, 0, combo, miss, 0, 0), dot.At(1, 1), rule, out _);
        Invalid(() => new Piece("11").At(1, 8));
        Invalid(() => Place(1));
        Invalid(() => new Piece("000/111"));
        Check(Place(254).Clears == 1 && Place(254).Lines == 1, "row");
        Check(Place(Game.Lines[8] - 1).Clears == 1, "column");
        var cross = Game.Put(new((Game.Lines[0] | Game.Lines[1] | Game.Lines[8] | Game.Lines[9]) & ~0x303UL, 0, 2, 2, 0, 0), new Piece("11/11").At(1, 1), rule, out _);
        Check(cross.Lines == 4 && cross.Clears == 1 && cross.Combo == 3 && cross.Score == 584, "simultaneous");
        Check(Place(0, 4, 1).Combo == 4 && Place(0, 4, 2).Combo == 0, "combo");
        ulong checker = 0xaa55aa55aa55aa55;
        Result Solve(ulong b, params string[] codes) => new Search(new(Game.Encode(b), codes)).Run();
        Check(Solve(checker, "11").GameOver, "game over");
        Check(Solve(checker, "1", "11111", "11111").Plans[0].Steps.Length == 1, "partial");
        Check(Solve(0, "1", "1", "1").Plans[0].Steps.Length == 3, "identical");
        // A single missing cell on the first row unlocks the long bar.
        var forced = Solve((checker & ~255UL) | 254, "11111", "1", "1");
        Check(forced.Plans[0].Steps.Length == 3 && forced.Plans[0].Steps[0].Block == "1", "reordering");
        // Compare against an independent enumeration without pruning, even when
        // the chosen weighting ignores score and favours an unrelated feature.
        var testRules = new Rules(Break: 1, Cell: 2, Line: 12, Clear: 300);
        foreach (int combo in new[] { 0, 1, 5 })
        foreach (ulong board in new[] { 0x00fffeUL ^ 0x100UL, 0x7f7fUL, 0xfcUL, 0x7e7eUL, 0UL })
        {
            var data = new Input(Game.Encode(board), ["1","11"], Combo:combo, Rules:testRules,
                Mode:"custom", Weights:[0,0,0,0,0,0,1,0,0,0,0]);
            var initial = data.Initial();
            var expected = (-1, -1L, -1);
            for (int a = 0; a < 2; a++)
            {
                var first = new Piece(data.Blocks[a]);
                var second = new Piece(data.Blocks[1-a]);
                foreach (var one in first.Spots.Where(t => (initial.Board & t.Mask) == 0))
                {
                    var middle = Game.Put(initial, one, testRules, out _);
                    foreach (var two in second.Spots.Where(t => (middle.Board & t.Mask) == 0))
                    {
                        var final = Game.Put(middle, two, testRules, out _);
                        bool kept = final.Combo > 0 && (combo == 0 || middle.Combo > 0);
                        var key = (kept ? 1 : 0, final.Score, final.Combo);
                        if (key.CompareTo(expected) > 0) expected = key;
                    }
                }
            }
            var winner = new Search(data).Run().Plans.Single();
            bool intact = winner.Combo > 0 && (combo == 0 || winner.Steps.All(t => t.Combo > 0));
            Check((intact ? 1 : 0, winner.Score, winner.Combo) == expected, "single best continuous combo");
        }
        var rng = new Random(137);
        for (int trial = 0; trial < 3000; trial++)
        {
            var piece = Piece.Library[rng.Next(Piece.Library.Length)];
            var spot = piece.Spots[rng.Next(piece.Spots.Length)];
            ulong bits = ((ulong)rng.NextInt64() | ((ulong)rng.Next(2) << 63)) & ~spot.Mask;
            bool[,] a = new bool[8, 8];
            for (int i = 0; i < 64; i++) a[i / 8, i % 8] = ((bits >> i) & 1) != 0;
            var shape = piece.Code.Split('/');
            for (int y = 0; y < shape.Length; y++) for (int x = 0; x < shape[y].Length; x++)
                if (shape[y][x] == '1') a[y + spot.Row - 1, x + spot.Col - 1] = true;
            var range = Enumerable.Range(0, 8);
            var rows = range.Where(y => range.All(x => a[y, x])).ToArray();
            var cols = range.Where(x => range.All(y => a[y, x])).ToArray();
            ulong expected = 0;
            for (int i = 0; i < 64; i++) if (a[i / 8, i % 8] && !rows.Contains(i / 8) && !cols.Contains(i % 8)) expected |= 1UL << i;
            var actual = Game.Put(new(bits, 0, 0, 0, 0, 0), spot, rule, out _);
            Check(actual.Board == expected && actual.Lines == rows.Length + cols.Length, "matrix");
        }
        bool tradeoff = false;
        for (int i = 0; i < 300 && !tradeoff; i++)
        {
            ulong b = (ulong)rng.NextInt64();
            if (Game.Lines.Any(l => (l & b) == l)) continue;
            var input = new Input(Game.Encode(b), ["11", "10/11", "111"], Mode: "score");
            var high = new Search(input).Run(prioritizeCombo: false).Plans.FirstOrDefault();
            var safe = new Search(input with { Mode = "survival" }).Run(prioritizeCombo: false).Plans.FirstOrDefault();
            tradeoff = high?.Steps.Length == 3 && safe != null && high.Score > safe.Score && high.Mobility < safe.Mobility;
        }
        Check(tradeoff, "score / mobility");
        foreach (int depth in new[] { 0, 1, 2 })
        {
            var data = new Input(Game.Encode(0), ["111/010", "10/10/11", "11/11"], Depth: depth);
            var r = new Search(data).Run();
            Console.WriteLine($"Depth {depth}: {r.Ms:F1} ms, {r.States} states");
            Check(!r.TimedOut && r.Plans.Length == 1 && (depth == 0 || r.Plans.All(p => p.Survival != null)), "forecast");
            foreach (var p in r.Plans) Check(new Search(data).Evaluate(p.Steps.Select(s => s.Move).ToArray()).Score == p.Score, "replay");
        }
        Console.WriteLine("All engine checks passed, including 3000 matrix comparisons.");
    }
}
