using Microsoft.Data.Sqlite;
using System.Text.Json;
public class Storage
{
    readonly string connection;
    public Storage(string folder)
    {
        Directory.CreateDirectory(folder);
        connection = new SqliteConnectionStringBuilder { DataSource = Path.Combine(folder, "blockiq.db") }.ToString();
        using var db = Open();
        using var cmd = db.CreateCommand();
        cmd.CommandText = "CREATE TABLE IF NOT EXISTS log(id INTEGER PRIMARY KEY, kind TEXT, time TEXT, payload TEXT)";
        cmd.ExecuteNonQuery();
    }
    SqliteConnection Open() { var db = new SqliteConnection(connection); db.Open(); return db; }
    public void SaveWeights(double[] weights)
    {
        using var db = Open();
        using var cmd = db.CreateCommand();
        cmd.CommandText = """
            INSERT OR REPLACE INTO log(id, kind, time, payload)
            VALUES((SELECT MAX(id) FROM log WHERE kind='weights'), 'weights', datetime('now'), $data)
            """;
        cmd.Parameters.AddWithValue("$data", JsonSerializer.Serialize(weights));
        cmd.ExecuteNonQuery();
    }
    public object[] ReadWeights()
    {
        using var db = Open();
        using var cmd = db.CreateCommand();
        cmd.CommandText = "SELECT time,payload FROM log WHERE kind='weights' ORDER BY id DESC LIMIT 1";
        using var row = cmd.ExecuteReader();
        if (!row.Read()) return [];
        return [new { time = row.GetString(0) + "Z", data = JsonSerializer.Deserialize<double[]>(row.GetString(1)) }];
    }
}
