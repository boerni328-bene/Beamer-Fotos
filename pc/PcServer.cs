// Beamer-Fotos PC: kleiner Webserver im WLAN. Das Handy öffnet über den QR-Code eine Seite im Browser
// und schickt Fotos und Videos; sie landen im gewählten Ordner (Festplatte oder USB-Stick).
// Wird von Beamer-Fotos-PC.ps1 mit Add-Type übersetzt (C# 5, .NET Framework, ohne Zusatzbibliotheken).
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Windows.Forms;

public class PcServer
{
    public string WebDir;
    public string Folder;
    public string Token;
    public int Port;
    string settingsFile;
    TcpListener listener;
    readonly object gate = new object();
    readonly List<string> recent = new List<string>();
    int count;
    int duplicates;
    string lastError = "";
    string busyWith = "";

    public void Start()
    {
        string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "Beamer-Fotos-PC");
        Directory.CreateDirectory(dir);
        settingsFile = Path.Combine(dir, "einstellungen.txt");
        Load();
        for (int p = 8080; p <= 8099 && listener == null; p++)
        {
            try
            {
                var l = new TcpListener(IPAddress.Any, p);
                l.Start();
                listener = l;
                Port = p;
            }
            catch (SocketException) { }
        }
        if (listener == null) throw new Exception("Kein freier Port zwischen 8080 und 8099.");
        var t = new Thread(AcceptLoop);
        t.IsBackground = true;
        t.Start();
    }

    // ---- Einstellungen: Zielordner und Zugangscode ----

    void Load()
    {
        string folder = null, token = null;
        try
        {
            if (File.Exists(settingsFile))
            {
                foreach (var line in File.ReadAllLines(settingsFile, Encoding.UTF8))
                {
                    if (line.StartsWith("ordner=")) folder = line.Substring(7);
                    if (line.StartsWith("code=")) token = line.Substring(5);
                }
            }
        }
        catch (Exception) { }
        Folder = !string.IsNullOrEmpty(folder) ? folder :
            Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyPictures), "Vom Handy");
        Token = !string.IsNullOrEmpty(token) && token.Length >= 8 ? token : NewToken();
        Save();
    }

    void Save()
    {
        try { File.WriteAllLines(settingsFile, new[] { "ordner=" + Folder, "code=" + Token }, Encoding.UTF8); }
        catch (Exception) { }
    }

    static string NewToken()
    {
        const string chars = "abcdefghijkmnpqrstuvwxyz23456789";
        var bytes = new byte[10];
        using (var rng = RandomNumberGenerator.Create()) rng.GetBytes(bytes);
        var sb = new StringBuilder();
        foreach (var b in bytes) sb.Append(chars[b % chars.Length]);
        return sb.ToString();
    }

    // ---- Adresse im WLAN ----

    public static string LocalIp()
    {
        string fallback = null;
        foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (ni.OperationalStatus != OperationalStatus.Up || ni.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
            var props = ni.GetIPProperties();
            bool gateway = false;
            foreach (var g in props.GatewayAddresses)
                if (g.Address.AddressFamily == AddressFamily.InterNetwork && !g.Address.Equals(IPAddress.Any)) gateway = true;
            foreach (var a in props.UnicastAddresses)
            {
                if (a.Address.AddressFamily != AddressFamily.InterNetwork || IPAddress.IsLoopback(a.Address)) continue;
                string ip = a.Address.ToString();
                if (ip.StartsWith("169.254.")) continue;
                if (gateway) return ip;
                if (fallback == null) fallback = ip;
            }
        }
        return fallback ?? "127.0.0.1";
    }

    public string PhoneUrl() { return "http://" + LocalIp() + ":" + Port + "/?t=" + Token; }

    // ---- HTTP ----

    void AcceptLoop()
    {
        while (true)
        {
            TcpClient client;
            try { client = listener.AcceptTcpClient(); }
            catch (Exception) { return; }
            ThreadPool.QueueUserWorkItem(delegate { Handle(client); });
        }
    }

    class Request
    {
        public string Method, Path;
        public Dictionary<string, string> Query = new Dictionary<string, string>();
        public long Length;
        public byte[] Rest; // schon gelesener Anfang des Inhalts
        public bool Local;
    }

    void Handle(TcpClient client)
    {
        using (client)
        {
            try
            {
                client.ReceiveTimeout = 60000;
                client.SendTimeout = 60000;
                var stream = client.GetStream();
                var req = ReadHead(stream);
                if (req == null) return;
                var remote = client.Client.RemoteEndPoint as IPEndPoint;
                req.Local = remote != null && IPAddress.IsLoopback(remote.Address);
                Route(req, stream);
            }
            catch (Exception) { }
        }
    }

    static Request ReadHead(NetworkStream stream)
    {
        var buf = new byte[65536];
        int len = 0, end = -1;
        while (end < 0)
        {
            if (len == buf.Length) return null;
            int n = stream.Read(buf, len, buf.Length - len);
            if (n <= 0) return null;
            len += n;
            for (int i = Math.Max(0, len - n - 3); i + 3 < len; i++)
                if (buf[i] == 13 && buf[i + 1] == 10 && buf[i + 2] == 13 && buf[i + 3] == 10) { end = i; break; }
        }
        var head = Encoding.ASCII.GetString(buf, 0, end).Split(new[] { "\r\n" }, StringSplitOptions.None);
        var first = head[0].Split(' ');
        if (first.Length < 2) return null;
        var req = new Request();
        req.Method = first[0].ToUpperInvariant();
        string target = first[1];
        int q = target.IndexOf('?');
        req.Path = q < 0 ? target : target.Substring(0, q);
        if (q >= 0)
        {
            foreach (var part in target.Substring(q + 1).Split('&'))
            {
                if (part.Length == 0) continue;
                int e = part.IndexOf('=');
                string k = Uri.UnescapeDataString((e < 0 ? part : part.Substring(0, e)).Replace('+', ' '));
                string v = e < 0 ? "" : Uri.UnescapeDataString(part.Substring(e + 1).Replace('+', ' '));
                req.Query[k] = v;
            }
        }
        for (int i = 1; i < head.Length; i++)
        {
            int c = head[i].IndexOf(':');
            if (c > 0 && head[i].Substring(0, c).Trim().Equals("Content-Length", StringComparison.OrdinalIgnoreCase))
                long.TryParse(head[i].Substring(c + 1).Trim(), out req.Length);
        }
        int restLen = len - end - 4;
        req.Rest = new byte[restLen];
        Array.Copy(buf, end + 4, req.Rest, 0, restLen);
        return req;
    }

    string Param(Request r, string key) { string v; return r.Query.TryGetValue(key, out v) ? v : ""; }

    void Route(Request r, NetworkStream s)
    {
        if (r.Method == "GET" && r.Path == "/")
        {
            SendFile(s, r.Local ? "pc.html" : "handy.html");
            return;
        }
        if (r.Method == "GET" && (r.Path == "/qr.js" || r.Path == "/handy.html"))
        {
            SendFile(s, r.Path.Substring(1));
            return;
        }
        if (r.Path.StartsWith("/pc/"))
        {
            if (!r.Local) { Send(s, 403, "Nur am PC selbst.", "text/plain; charset=utf-8"); return; }
            PcRoute(r, s);
            return;
        }
        if (r.Path.StartsWith("/api/"))
        {
            if (Param(r, "t") != Token) { Json(s, 403, "{\"error\":\"Zugang abgelaufen\"}"); return; }
            if (r.Path == "/api/info") { Json(s, 200, InfoJson()); return; }
            if (r.Path == "/api/upload" && (r.Method == "PUT" || r.Method == "POST")) { Upload(r, s); return; }
        }
        Send(s, 404, "Nicht gefunden", "text/plain; charset=utf-8");
    }

    void PcRoute(Request r, NetworkStream s)
    {
        if (r.Path == "/pc/status") { Json(s, 200, StatusJson()); return; }
        if (r.Path == "/pc/ordner" && r.Method == "POST")
        {
            string picked = PickFolder();
            if (picked != null)
            {
                lock (gate) { Folder = picked; lastError = ""; }
                Save();
            }
            Json(s, 200, StatusJson());
            return;
        }
        if (r.Path == "/pc/oeffnen" && r.Method == "POST")
        {
            try
            {
                Directory.CreateDirectory(Folder);
                Process.Start("explorer.exe", "\"" + Folder + "\"");
            }
            catch (Exception) { }
            Json(s, 200, "{\"ok\":true}");
            return;
        }
        if (r.Path == "/pc/neuercode" && r.Method == "POST")
        {
            lock (gate) Token = NewToken();
            Save();
            Json(s, 200, StatusJson());
            return;
        }
        Send(s, 404, "Nicht gefunden", "text/plain; charset=utf-8");
    }

    string FolderLabel()
    {
        try
        {
            var root = Path.GetPathRoot(Folder);
            var drive = new DriveInfo(root);
            string kind = drive.DriveType == DriveType.Removable ? "USB-Stick" : "Festplatte";
            return kind;
        }
        catch (Exception) { return "Ordner"; }
    }

    long FreeBytes()
    {
        try { return new DriveInfo(Path.GetPathRoot(Folder)).AvailableFreeSpace; }
        catch (Exception) { return -1; }
    }

    string InfoJson()
    {
        return "{\"ok\":true,\"folder\":" + Str(Path.GetFileName(Folder.TrimEnd('\\')) ?? Folder) +
            ",\"location\":" + Str(FolderLabel()) + ",\"free\":" + FreeBytes() + "}";
    }

    string StatusJson()
    {
        lock (gate)
        {
            var sb = new StringBuilder();
            sb.Append("{\"url\":").Append(Str(PhoneUrl()));
            sb.Append(",\"folder\":").Append(Str(Folder));
            sb.Append(",\"location\":").Append(Str(FolderLabel()));
            sb.Append(",\"free\":").Append(FreeBytes());
            sb.Append(",\"count\":").Append(count);
            sb.Append(",\"duplicates\":").Append(duplicates);
            sb.Append(",\"busy\":").Append(Str(busyWith));
            sb.Append(",\"error\":").Append(Str(lastError));
            sb.Append(",\"recent\":[");
            for (int i = 0; i < recent.Count; i++) { if (i > 0) sb.Append(','); sb.Append(Str(recent[i])); }
            sb.Append("]}");
            return sb.ToString();
        }
    }

    // ---- Empfangen ----

    static readonly char[] Bad = Path.GetInvalidFileNameChars();

    static string Clean(string name, int max)
    {
        var sb = new StringBuilder();
        foreach (char c in name ?? "") sb.Append(Array.IndexOf(Bad, c) >= 0 || c < 32 ? '_' : c);
        string n = sb.ToString().Trim().Trim('.').Trim();
        if (n.Length > max) n = n.Substring(0, max);
        return n;
    }

    void Upload(Request r, NetworkStream s)
    {
        string name = Clean(Path.GetFileName(Param(r, "name").Replace('/', '\\')), 150);
        if (name.Length == 0) name = "foto.jpg";
        string sub = Clean(Param(r, "folder"), 80);
        string dir;
        lock (gate) dir = sub.Length > 0 ? Path.Combine(Folder, sub) : Folder;
        string temp = null;
        try
        {
            Directory.CreateDirectory(dir);
            string target = Path.Combine(dir, name);
            // Gleicher Name und gleiche Größe: schon vorhanden, nicht doppelt speichern.
            if (File.Exists(target) && new FileInfo(target).Length == r.Length)
            {
                Drain(r, s);
                lock (gate) duplicates++;
                Json(s, 200, "{\"ok\":true,\"duplicate\":true}");
                return;
            }
            lock (gate) busyWith = (sub.Length > 0 ? sub + "\\" : "") + name;
            temp = Path.Combine(dir, "." + Guid.NewGuid().ToString("N") + ".teil");
            using (var f = new FileStream(temp, FileMode.CreateNew, FileAccess.Write, FileShare.None, 1 << 16))
            {
                f.Write(r.Rest, 0, (int)Math.Min(r.Rest.Length, r.Length));
                long left = r.Length - Math.Min(r.Rest.Length, r.Length);
                var buf = new byte[1 << 16];
                while (left > 0)
                {
                    int n = s.Read(buf, 0, (int)Math.Min(buf.Length, left));
                    if (n <= 0) throw new IOException("Verbindung unterbrochen");
                    f.Write(buf, 0, n);
                    left -= n;
                }
            }
            string final;
            lock (gate)
            {
                final = target;
                string stem = Path.GetFileNameWithoutExtension(name), ext = Path.GetExtension(name);
                for (int i = 2; File.Exists(final); i++) final = Path.Combine(dir, stem + " (" + i + ")" + ext);
                File.Move(temp, final);
                temp = null;
            }
            long ms;
            if (long.TryParse(Param(r, "mtime"), NumberStyles.Integer, CultureInfo.InvariantCulture, out ms) && ms > 0)
            {
                try { File.SetLastWriteTime(final, new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc).AddMilliseconds(ms).ToLocalTime()); }
                catch (Exception) { }
            }
            lock (gate)
            {
                count++;
                busyWith = "";
                lastError = "";
                recent.Insert(0, (sub.Length > 0 ? sub + "\\" : "") + Path.GetFileName(final));
                if (recent.Count > 30) recent.RemoveAt(recent.Count - 1);
            }
            Json(s, 200, "{\"ok\":true}");
        }
        catch (Exception e)
        {
            lock (gate) { busyWith = ""; lastError = name + ": " + e.Message; }
            if (temp != null) { try { File.Delete(temp); } catch (Exception) { } }
            try { Json(s, 500, "{\"error\":" + Str(e.Message) + "}"); } catch (Exception) { }
        }
    }

    static void Drain(Request r, NetworkStream s)
    {
        long left = r.Length - Math.Min(r.Rest.Length, r.Length);
        var buf = new byte[1 << 16];
        while (left > 0)
        {
            int n = s.Read(buf, 0, (int)Math.Min(buf.Length, left));
            if (n <= 0) break;
            left -= n;
        }
    }

    // ---- Ordner wählen (Fenster von Windows) ----

    string PickFolder()
    {
        string result = null;
        var th = new Thread(delegate ()
        {
            using (var owner = new Form())
            using (var d = new FolderBrowserDialog())
            {
                owner.TopMost = true;
                owner.ShowInTaskbar = false;
                d.Description = "Ordner für die Fotos vom Handy wählen (Festplatte oder USB-Stick)";
                d.ShowNewFolderButton = true;
                if (Directory.Exists(Folder)) d.SelectedPath = Folder;
                if (d.ShowDialog(owner) == DialogResult.OK && d.SelectedPath.Length > 0) result = d.SelectedPath;
            }
        });
        th.SetApartmentState(ApartmentState.STA);
        th.Start();
        th.Join();
        return result;
    }

    // ---- Antworten ----

    void SendFile(NetworkStream s, string file)
    {
        string path = Path.Combine(WebDir, file);
        if (!File.Exists(path)) { Send(s, 404, "Nicht gefunden", "text/plain; charset=utf-8"); return; }
        string type = file.EndsWith(".js") ? "text/javascript; charset=utf-8" : "text/html; charset=utf-8";
        Send(s, 200, File.ReadAllBytes(path), type);
    }

    static void Json(NetworkStream s, int status, string json) { Send(s, status, json, "application/json; charset=utf-8"); }

    static void Send(NetworkStream s, int status, string text, string type) { Send(s, status, Encoding.UTF8.GetBytes(text), type); }

    static void Send(NetworkStream s, int status, byte[] body, string type)
    {
        string reason = status == 200 ? "OK" : status == 403 ? "Forbidden" : status == 404 ? "Not Found" : "Error";
        string head = "HTTP/1.1 " + status + " " + reason + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.Length +
            "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        var h = Encoding.ASCII.GetBytes(head);
        s.Write(h, 0, h.Length);
        s.Write(body, 0, body.Length);
        s.Flush();
    }

    static string Str(string v)
    {
        var sb = new StringBuilder("\"");
        foreach (char c in v ?? "")
        {
            if (c == '"' || c == '\\') sb.Append('\\').Append(c);
            else if (c < 32) sb.Append("\\u").Append(((int)c).ToString("x4"));
            else sb.Append(c);
        }
        return sb.Append('"').ToString();
    }
}
