using System.Diagnostics;
using System.Numerics;
using static System.Numerics.BitOperations;

public record Plan(Step[] Steps, long Score, int Combo, int Lines, int Empty, int Clears, double Fitness, double Mobility, double? Survival, double Rank, string Reason);
public record Result(Plan[] Plans, long States, double Ms, bool TimedOut, bool GameOver);
public class Search
{
    public static readonly Dictionary<string, double[]> Modes = new()
    {
        ["balanced"] = [15, 14, 12, 10, 7, 15, 8, 7, 5, 3, 4],
        ["combo"] = [7, 34, 15, 4, 4, 8, 19, 2, 2, 2, 3],
        ["score"] = [65, 6, 10, 2, 9, 3, 1, 1, 1, 1, 1],
        ["survival"] = [5, 10, 5, 20, 5, 30, 0, 0, 15, 0, 10]
    };
    public static double[] Normalize(double[]? w)
    {
        if (w is not { Length: 11 } || w.Any(v => v < 0 || v > 100) || w.Sum() <= 0) throw new ArgumentException("Cần 11 trọng số từ 0 đến 100 và tổng dương.");
        double sum = w.Sum();
        return w.Select(v => 100 * v / sum).ToArray();
    }
    readonly Input input;
    readonly State start;
    readonly Piece[] pieces;
    readonly Rules rules;
    readonly double[] weights;
    readonly CancellationToken token;
    readonly Stopwatch clock = new();
    readonly Dictionary<ulong, Features> cache = new();
    readonly HashSet<(State, int, bool)> visited = new();
    readonly List<Plan> best = new();
    readonly (int Index, Spot Spot)[] path = new (int, Spot)[3];
    int longest;
    bool recommend;
    (int continuity, long points, int combo) priority;
    long states;
    bool timeout;
    public Search(Input data, CancellationToken ct = default)
    {
        input = data; start = data.Initial(); token = ct;
        rules = data.Rules ?? new();
        pieces = data.Blocks.Select(c => new Piece(c)).ToArray();
        weights = Normalize(data.Mode == "custom" ? data.Weights : Modes.GetValueOrDefault(data.Mode));
    }
    readonly record struct Features(double Mobility, double Potential, double Large, double Holes, double Split, double Risk);
    static ulong Adj(ulong b) => (b << 8) | (b >> 8) | ((b & 0xfefefefefefefefe) >> 1) | ((b & 0x7f7f7f7f7f7f7f7f) << 1);
    // Each bit of a represents a possible top-left anchor.
    static readonly (ulong anchors, int[] offsets)[] Tests = Piece.Library.Select(t =>
        (t.Spots.Aggregate(0UL, (bits, p) => bits | (1UL << (8 * (p.Row - 1) + p.Col - 1))),
        Enumerable.Range(0, 64).Where(i => (t.Spots[0].Mask >> i & 1) != 0).ToArray())).ToArray();
    static readonly double TotalAnchors = Piece.Library.Sum(p => p.Spots.Length);
    Features Inspect(ulong b)
    {
        if (cache.TryGetValue(b, out var f)) return f;
        ulong free = ~b, rest = free;
        int groups = 0, available = 0, count = 0, near = 0;
        while (rest != 0)
        {
            groups++;
            ulong component = rest & (~rest + 1), prev;
            do { prev = component; component |= Adj(component) & free; } while (prev != component);
            rest &= ~component;
        }
        foreach (var (anchors, offsets) in Tests)
        {
            ulong a = anchors;
            foreach (int i in offsets) { a &= free >> i; if (a == 0) break; }
            if (a != 0) available++;
            count += PopCount(a);
        }
        foreach (ulong line in Game.Lines) if (PopCount(b & line) >= 6) near++;
        ulong h = free & (free >> 1) & (free >> 2) & 0x3f3f3f3f3f3f3f3f;
        double coverage = (double)available / Tests.Length;
        f = new(.65 * coverage + .35 * count / TotalAnchors, near / 16d, Math.Min(1, PopCount(h & (h >> 8) & (h >> 16)) / 8d),
            Math.Min(1, PopCount(free & ~Adj(free)) / 6d), Math.Min(1, Math.Max(0, groups - 1) / 8d), Math.Pow(1 - coverage, 3));
        if (cache.Count < 120000) cache[b] = f;
        return f;
    }
    double Fitness(State s)
    {
        var f = Inspect(s.Board);
        double gain = s.Score - start.Score;
        Span<double> v = [gain/(gain+100),s.Combo/(s.Combo+3d)*(1-.4*s.Miss/rules.Break),
            Math.Min(1,s.Lines/6d),PopCount(~s.Board)/64d,Math.Min(1,s.Clears),f.Mobility,f.Potential,f.Large,-f.Holes,-f.Split,-f.Risk];
        double total = 0;
        for (int i = 0; i < v.Length; i++) total += weights[i] * v[i];
        return total;
    }
    public Plan Evaluate(Move[] moves)
    {
        if (moves == null || moves.Length > pieces.Length) throw new ArgumentException("Quá số khối.");
        State s = start;
        List<Step> steps = [];
        int used = 0;
        foreach (var m in moves)
        {
            if (m == null || m.Index < 0 || m.Index >= pieces.Length || (used & (1 << m.Index)) != 0) throw new ArgumentException("Sai chỉ số khối.");
            used |= 1 << m.Index;
            var t = pieces[m.Index]; var p = t.At(m.Row, m.Col);
            var next = Game.Put(s, p, rules, out int flags);
            int[] Lines(int shift) => Enumerable.Range(1, 8).Where(i => (flags & (1 << (i - 1 + shift))) != 0).ToArray();
            steps.Add(new(m, t.Code, Game.Encode(s.Board), Game.Encode(s.Board | p.Mask), Game.Encode(next.Board), Lines(0), Lines(8), next.Score, next.Combo, next.Miss, next.Board == 0));
            s = next;
        }
        var f = Inspect(s.Board);
        var fit = Fitness(s);
        string reason = (steps.Count < pieces.Length ? "Còn khối chưa đặt. " : "") + (s.Clears > 0 ? "Dọn sạch bàn. " : "") +
            $"Xóa {s.Lines} dòng, còn {PopCount(~s.Board)} ô trống và {PopCount((~s.Board) & ~Adj(~s.Board))} ô trống cô lập.";
        return new(steps.ToArray(), s.Score, s.Combo, s.Lines, PopCount(~s.Board), s.Clears, fit, f.Mobility, null, fit, reason);
    }
    bool Expired()
    {
        token.ThrowIfCancellationRequested();
        return timeout |= clock.ElapsedMilliseconds >= input.Limit;
    }
    void Visit(State s, int used, int depth, bool broken)
    {
        if ((++states & 1023) == 0 && Expired()) return;
        bool advanced = false;
        if (depth < pieces.Length)
        {
            if (!visited.Add((s, used, broken))) return;
            for (int i = 0; i < pieces.Length; i++)
            {
                if ((used & (1 << i)) != 0) continue;
                bool same = false;
                for (int j = 0; j < i; j++) if ((used & (1 << j)) == 0 && pieces[i].Code == pieces[j].Code) same = true;
                if (same) continue;
                foreach (var p in pieces[i].Spots)
                {
                    if ((p.Mask & s.Board) != 0) continue;
                    advanced = true;
                    path[depth] = (i, p);
                    var next = Game.Put(s, p, rules, out _);
                    Visit(next, used | (1 << i), depth + 1,
                        broken || (s.Combo > 0 && next.Combo == 0));
                    if (timeout) return;
                }
            }
        }
        if (advanced || depth < longest || depth == 0) return;
        if (depth > longest) { longest = depth; best.Clear(); priority = default; }
        // Compare every terminal path before limiting the shortlist for lookahead.
        // A combo that restarted after a miss is not a continuous combo.
        if (recommend)
        {
            int continuity = start.Combo > 0 ? (broken ? 0 : 1) : (s.Combo > 0 ? 1 : 0);
            var key = (continuity, s.Score, s.Combo);
            int order = key.CompareTo(priority);
            if (order < 0) return;
            if (order > 0) { priority = key; best.Clear(); }
        }
        double fit = Fitness(s);
        // Without lookahead, only the current winner needs a replay.
        if (input.Depth == 0)
        {
            if (best.Count != 0 && fit <= best[0].Fitness) return;
            best.Clear();
            best.Add(Replay(depth));
            return;
        }
        if (best.Count == 10 && fit <= best[^1].Fitness) return;
        string end = Game.Encode(s.Board); int old = best.FindIndex(x => x.Steps[^1].After == end);
        if (old >= 0) { if (best[old].Fitness >= fit) return; best.RemoveAt(old); }
        best.Add(Replay(depth));
        best.Sort((x, y) => y.Fitness.CompareTo(x.Fitness));
        if (best.Count > 10) best.RemoveAt(10);
    }
    Plan Replay(int depth)
    {
        var moves = new Move[depth];
        for (int i = 0; i < depth; i++)
        {
            var (index, spot) = path[i];
            moves[i] = new(index, spot.Row, spot.Col);
        }
        return Evaluate(moves);
    }
    // Beam expansion within each hypothetical hand. All candidates see the same seeded draws.
    (double survival, double utility) Forecast(Plan plan)
    {
        var rng = new Random(2026);
        var last = plan.Steps[^1];
        State initial = new((input with { Board = last.After }).Initial().Board, last.Score, last.Combo, last.Miss, 0, 0);
        int trials = input.Depth == 1 ? 10 : 32, rounds = input.Depth == 1 ? 1 : 3, alive = 0;
        double value = 0;
        for (int t = 0; t < trials; t++)
        {
            var s = initial; bool failed = false;
            for (int r = 0; r < rounds; r++)
            {
                Piece[] hand = Draw(rng);
                if (failed) continue;
                List<(State s, int mask, double val)> beam = [(s, 0, 0)];
                for (int k = 0; k < 3; k++)
                {
                    if (Expired()) return (0, 0);
                    var next = new List<(State s, int mask, double val)>();
                    foreach (var node in beam) for (int i = 0; i < 3; i++) if ((node.mask & (1 << i)) == 0)
                        foreach (var p in hand[i].Spots) if ((p.Mask & node.s.Board) == 0)
                        {
                            var n = Game.Put(node.s, p, rules, out _);
                            states++;
                            next.Add((n, node.mask | (1 << i), Fitness(n)));
                        }
                    beam = next.OrderByDescending(x => x.val).DistinctBy(x => (x.s.Board, x.mask)).Take(4).ToList();
                    if (beam.Count == 0) { failed = true; break; }
                }
                if (!failed) { s = beam[0].s; value += beam[0].val / rounds; }
            }
            if (!failed) alive++;
        }
        return ((double)alive / trials, value / trials);
    }
    public static Piece[] Draw(Random rng) => Enumerable.Range(0, 3).Select(_ => Piece.Library[rng.Next(Piece.Library.Length)]).ToArray();
    public Result Run(bool prioritizeCombo = true)
    {
        clock.Start();
        recommend = prioritizeCombo;
        Visit(start, 0, 0, false);
        if (input.Depth > 0 && longest == pieces.Length && !timeout)
        {
            List<Plan> ranked = [];
            foreach (var plan in best)
            {
                var (rate, utility) = Forecast(plan);
                if (timeout) break;
                ranked.Add(plan with { Survival = rate, Rank = .65 * plan.Fitness + .2 * utility + 15 * rate });
            }
            if (!timeout) return new(ranked.OrderByDescending(p => p.Rank).Take(1).ToArray(), states, clock.Elapsed.TotalMilliseconds, false, false);
        }
        return new(best.Take(1).ToArray(), states, clock.Elapsed.TotalMilliseconds, timeout, best.Count == 0);
    }
}


