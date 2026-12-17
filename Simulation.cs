public record Batch(int Seed = 42, int Games = 3, int Turns = 10, string Mode = "balanced", double[]? Weights = null, Rules? Rules = null);
public static class Simulation
{
    public static object Run(Batch b, CancellationToken ct)
    {
        if (b.Games is < 1 or > 30 || b.Turns is < 1 or > 100) throw new ArgumentException("Chọn 1–30 ván, 1–100 lượt.");
        var scores = new long[b.Games]; var hands = new int[b.Games]; var lines = new int[b.Games];
        var combos = new int[b.Games]; var peak = new int[b.Games]; var clears = new int[b.Games]; var moves = new int[b.Games];
        Parallel.For(0, b.Games, new ParallelOptions { MaxDegreeOfParallelism = 3, CancellationToken = ct }, i =>
        {
            Random rng = new(b.Seed + i);
            Input data = new(new string('0', 64), [], Mode: b.Mode, Weights: b.Weights, Rules: b.Rules, Limit: 30000);
            for (int j = 0; j < b.Turns; j++)
            {
                data = data with { Blocks = Search.Draw(rng).Select(t => t.Code).ToArray() };
                var p = new Search(data, ct).Run(prioritizeCombo: false).Plans.FirstOrDefault();
                if (p == null) break;
                var last = p.Steps[^1];
                scores[i] = p.Score; lines[i] += p.Lines; clears[i] += p.Clears;
                combos[i] += p.Steps.Sum(s => s.Combo); moves[i] += p.Steps.Length;
                peak[i] = Math.Max(peak[i], p.Steps.Max(s => s.Combo));
                if (p.Steps.Length < 3) break;
                hands[i]++;
                data = data with { Board = last.After, Score = p.Score, Combo = p.Combo, Miss = last.Miss };
            }
        });
        return new
        {
            config = b,
            avg = scores.Average(),
            max = scores.Max(),
            hands = hands.Average(),
            lines = lines.Average(),
            combo = (double)combos.Sum() / Math.Max(1, moves.Sum()),
            peak = peak.Max(),
            clears = clears.Sum(),
            scores
        };
    }
}
