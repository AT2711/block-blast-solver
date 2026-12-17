using System.Numerics;

public record Rules(int Break = 3, int Cell = 1, int Line = 10, int Clear = 100)
{
    public void Validate()
    {
        if (Break is < 1 or > 10 || Cell is < 0 or > 100 || Line is < 0 or > 100 || Clear is < 0 or > 10000)
            throw new ArgumentException("Luật điểm ngoài giới hạn.");
    }
}
public record Input(string Board, string[] Blocks, long Score = 0, int Combo = 0, int Miss = 0,
    string Mode = "balanced", int Depth = 0, double[]? Weights = null, Rules? Rules = null, int Limit = 5000)
{
    public State Initial()
    {
        if (Board is not { Length: 64 } || Board.Any(c => c != '0' && c != '1') ||
            Blocks is not { Length: >= 1 and <= 3 } || Combo is < 0 or > 100000 || Score is < 0 or > 1000000000000 ||
            Miss is < 0 or > 10 || Depth is < 0 or > 2 || Limit is < 100 or > 30000)
            throw new ArgumentException("Kiểm tra 64 ô, khối và các thông số lượt.");
        (Rules ?? new()).Validate();
        ulong bits = 0;
        for (int i = 0; i < 64; i++) if (Board[i] == '1') bits |= 1UL << i;
        if (Game.Lines.Any(m => (bits & m) == m)) throw new ArgumentException("Bàn đầu vào còn hàng hoặc cột đầy. Hãy kiểm tra lại.");
        return new(bits, Score, Combo, Miss, 0, 0);
    }
}
public readonly record struct Spot(int Row, int Col, ulong Mask);
public class Piece
{
    public string Code { get; }
    public Spot[] Spots { get; }
    public Piece(string code)
    {
        if (string.IsNullOrEmpty(code) || code.Length > 29) throw new ArgumentException("Khối không hợp lệ.");
        string[] a = code.Split('/');
        int w = a[0].Length;
        if (w is < 1 or > 5 || a.Length > 5 || a.Any(s => s.Length != w || s.Any(c => c != '0' && c != '1')) ||
           !a[0].Contains('1') || !a[^1].Contains('1') || !a.Any(s => s[0] == '1') || !a.Any(s => s[^1] == '1'))
            throw new ArgumentException("Khối phải nằm gọn trong lưới 5 × 5, bỏ viền trống.");
        Code = code;
        ulong m = 0;
        for (int y = 0; y < a.Length; y++) for (int x = 0; x < w; x++) if (a[y][x] == '1') m |= 1UL << (8 * y + x);
        Spots = (from y in Enumerable.Range(0, 9 - a.Length)
                 from x in Enumerable.Range(0, 9 - w)
                 select new Spot(y + 1, x + 1, m << (8 * y + x))).ToArray();
    }
    public Spot At(int row, int col)
    {
        foreach (var p in Spots) if (p.Row == row && p.Col == col) return p;
        throw new ArgumentException("Vị trí vượt bàn cờ.");
    }
    public static readonly Piece[] Library = Build();
    static Piece[] Build()
    {
        var set = new HashSet<string>();
        foreach (var code in new[] { "1", "11", "111", "1111", "11111", "11/11", "111/111", "111/111/111", "10/11", "10/10/11", "01/01/11", "100/100/111", "111/010", "011/110", "110/011", "10/01", "100/010/001" })
        {
            string[] a = code.Split('/');
            for (int k = 0; k < 4; k++)
            {
                set.Add(string.Join('/', a));
                a = Enumerable.Range(0, a[0].Length).Select(x => new string(a.Reverse().Select(s => s[x]).ToArray())).ToArray();
            }
        }
        return set.Select(c => new Piece(c)).ToArray();
    }
}
public readonly record struct State(ulong Board, long Score, int Combo, int Miss, int Lines, int Clears);
public record Move(int Index, int Row, int Col);
public record Step(Move Move, string Block, string Before, string Placed, string After, int[] Rows, int[] Cols, long Score, int Combo, int Miss, bool AllClear);
public static class Game
{
    public static readonly ulong[] Lines = [.. Enumerable.Range(0, 8).Select(i => 255UL << (8 * i)), .. Enumerable.Range(0, 8).Select(i => 0x0101010101010101UL << i)];
    public static string Encode(ulong b) => new(Enumerable.Range(0, 64).Select(i => (b >> i & 1) == 1 ? '1' : '0').ToArray());
    public static State Put(State s, Spot p, Rules rules, out int flags)
    {
        if ((s.Board & p.Mask) != 0 || p.Mask == 0) throw new ArgumentException("Khối chồng ô đã đặt.");
        ulong b = s.Board | p.Mask, remove = 0;
        flags = 0;
        for (int i = 0; i < 16; i++) if ((b & Lines[i]) == Lines[i]) { remove |= Lines[i]; flags |= 1 << i; }
        b &= ~remove;
        int n = BitOperations.PopCount((uint)flags), miss = n > 0 ? 0 : Math.Min(rules.Break, s.Miss + 1);
        int combo = n > 0 ? s.Combo + 1 : miss >= rules.Break ? 0 : s.Combo;
        long score = s.Score + rules.Cell * BitOperations.PopCount(p.Mask) + (long)rules.Line * n * n * combo + (b == 0 ? rules.Clear : 0);
        return new(b, score, combo, miss, s.Lines + n, s.Clears + (b == 0 ? 1 : 0));
    }
    public static bool Over(ulong b, IEnumerable<Piece> pieces) => !pieces.Any(t => t.Spots.Any(p => (p.Mask & b) == 0));
}
