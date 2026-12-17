using System.Diagnostics;
using System.Text.Json;
if (args.Contains("--test")) { Checks.Run(); return; }
var builder = WebApplication.CreateBuilder(args);
builder.WebHost.ConfigureKestrel(o => o.Limits.MaxRequestBodySize = 10_000_000);
var app = builder.Build();
var root = app.Environment.ContentRootPath;
var store = new Storage(Path.Combine(root, "data"));
var workers = new SemaphoreSlim(3);
app.Use(async (ctx, next) =>
{
    try { await next(); }
    catch (ArgumentException ex) { ctx.Response.StatusCode = 400; await ctx.Response.WriteAsJsonAsync(new { error = ex.Message }); }
    catch (OperationCanceledException) when (ctx.RequestAborted.IsCancellationRequested) { }
});
app.UseDefaultFiles(); app.UseStaticFiles();
app.MapGet("/api/blocks", () => Piece.Library.Select(t => t.Code));
app.MapGet("/api/strategies", () => Search.Modes);
// Only aggregate counters live for the lifetime of this process.
var statsLock = new object();
long count = 0, totalStates = 0, complete = 0, maxScore = 0;
double totalMs = 0;
app.MapGet("/api/statistics", () =>
{
    lock (statsLock)
        return new { count, ms = totalMs / Math.Max(1, count), states = totalStates,
            complete = (double)complete / Math.Max(1, count), max = maxScore };
});
app.MapGet("/api/settings/weights", () => Results.Json(store.ReadWeights()));
app.MapPut("/api/settings/weights", (double[] w) => { var normalized = Search.Normalize(w); store.SaveWeights(normalized); return normalized; });
app.MapPost("/api/board/validate", (Input input) =>
{
    _ = new Search(input);
    return new { valid = true, gameOver = Game.Over(input.Initial().Board, input.Blocks.Select(c => new Piece(c))) };
});
async Task<Result> Analyze(Input input, HttpRequest request, CancellationToken ct)
{
    await workers.WaitAsync(ct);
    try
    {
        var result = new Search(input, ct).Run();
        if (request.Path == "/api/solver/analyze")
        {
            var plan = result.Plans.FirstOrDefault();
            lock (statsLock)
            {
                count++;
                totalMs += result.Ms;
                totalStates += result.States;
                if (plan?.Steps.Length == input.Blocks.Length) complete++;
                maxScore = Math.Max(maxScore, plan?.Score ?? 0);
            }
        }
        return result;
    }
    finally { workers.Release(); }
}
app.MapPost("/api/solver/analyze", Analyze);
app.MapPost("/api/solver/preview", Analyze);
app.MapPost("/api/solver/evaluate", (Evaluation req) => new Search(req.Input ?? throw new ArgumentException("Thiếu bàn.")).Evaluate(req.Moves));
app.MapPost("/api/game/place", (Placement req) => new Search(req.Input ?? throw new ArgumentException("Thiếu bàn.")).Evaluate([req.Move]).Steps[0]);
app.MapGet("/api/game/draw", (int seed, int turn) =>
{
    var rng = new Random(seed);
    for (int i = 0; i < Math.Clamp(turn, 0, 10000); i++) Search.Draw(rng);
    return Search.Draw(rng).Select(t => t.Code);
});
async Task<object> BatchRun(Batch batch, CancellationToken ct)
{
    await workers.WaitAsync(ct);
    try
    {
        return Simulation.Run(batch, ct);
    }
    finally { workers.Release(); }
}
app.MapPost("/api/game/simulate", (Batch b, CancellationToken ct) => BatchRun(b with { Games = 1 }, ct));
app.MapPost("/api/simulation/batch", BatchRun);
app.MapPost("/api/board/recognize", async (HttpRequest req, CancellationToken ct) =>
{
    if (req.ContentType is not ("image/jpeg" or "image/png" or "image/webp")) throw new ArgumentException("Chọn PNG, JPEG hoặc WebP.");
    string python = Environment.GetEnvironmentVariable("BLOCKIQ_PYTHON") ?? Path.Combine(root, ".venv", "Scripts", "python.exe");
    if (!File.Exists(python)) throw new ArgumentException("Chạy setup-vision.cmd để bật đọc ảnh.");
    await workers.WaitAsync(ct);
    try
    {
        using var p = Process.Start(new ProcessStartInfo(python)
        {
            ArgumentList = { Path.Combine(root, "vision", "read.py") },
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            UseShellExecute = false,
            CreateNoWindow = true
        })!;
        using var timer = CancellationTokenSource.CreateLinkedTokenSource(ct);
        timer.CancelAfter(45000);
        using var registration = timer.Token.Register(() => { if (!p.HasExited) p.Kill(true); });
        var output = p.StandardOutput.ReadToEndAsync(); var error = p.StandardError.ReadToEndAsync();
        await req.Body.CopyToAsync(p.StandardInput.BaseStream, ct);
        p.StandardInput.Close(); await p.WaitForExitAsync(ct);
        if (p.ExitCode != 0) { app.Logger.LogWarning("{err}", await error); throw new ArgumentException("Không tìm thấy lưới 8 × 8. Hãy thử ảnh rõ hơn."); }
        return JsonSerializer.Deserialize<JsonElement>(await output);
    }
    finally { workers.Release(); }
});
app.Run();
record Evaluation(Input Input, Move[] Moves);
record Placement(Input Input, Move Move);

