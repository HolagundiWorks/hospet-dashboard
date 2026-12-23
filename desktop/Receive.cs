using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Authentication;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Interop;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;

[assembly: AssemblyTitle("ARLU Receive")]
[assembly: AssemblyProduct("ARLU Receive")]
[assembly: AssemblyDescription("Receives files from ARLU, The Architect's Launcher")]
[assembly: AssemblyCompany("HolagundiWorks")]
[assembly: AssemblyVersion("1.0.0.0")]

/// <summary>
/// The computer's end of ARLU's Send to PC. Speaks version 2 of the open LocalSend protocol
/// (github.com/localsend/protocol): HTTPS on port 53317 with self-signed certificates on both sides.
/// </summary>
static class Program {
    [STAThread]
    static void Main() {
        bool first;
        using (new Mutex(true, "ARLU Receive", out first)) {
            if (!first) { MessageBox.Show("ARLU Receive is already open.", "ARLU Receive"); return; }
            new Application().Run(new Screen().Window);
        }
    }
}

/// <summary>A file on offer or on its way.</summary>
sealed class Item {
    public string Id, Name, Sha, Token; public long Size; public bool Started, Finished;
}

sealed class Offer {
    public string From, Session, Sender; public IPAddress Address;
    public readonly Dictionary<string, Item> Files = new Dictionary<string, Item>();
    public readonly ManualResetEvent Answered = new ManualResetEvent(false);
    public volatile bool Accepted;
    public DateTime Touched = DateTime.UtcNow; public int Uploading;
}

sealed class Screen {
    [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr window, int what, ref int value, int size);

    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr window, int how);
    [DllImport("user32.dll")] static extern bool FlashWindow(IntPtr window, bool invert);

    public readonly Window Window;
    readonly TextBlock heading, detail; readonly StackPanel choice, files; readonly FrameworkElement progress; readonly ScaleTransform done;
    Offer asking; DateTime asked;

    public Screen() {
        using (Stream xaml = Assembly.GetExecutingAssembly().GetManifestResourceStream("ReceiveWindow.xaml")) Window = (Window)XamlReader.Load(xaml);
        string folder = AppDomain.CurrentDomain.BaseDirectory;
        if (File.Exists(Path.Combine(folder, "GoogleSansFlex.ttf"))) Window.FontFamily = new FontFamily(new Uri(folder), "./#Google Sans Flex, Segoe UI");
        using (Stream icon = Assembly.GetExecutingAssembly().GetManifestResourceStream("arlu.ico"))
            Window.Icon = BitmapFrame.Create(icon, BitmapCreateOptions.None, BitmapCacheOption.OnLoad);
        heading = Find<TextBlock>("Heading"); detail = Find<TextBlock>("Detail");
        choice = Find<StackPanel>("Choice"); files = Find<StackPanel>("Files"); progress = Find<FrameworkElement>("Progress"); done = Find<ScaleTransform>("Done");
        Find<TextBlock>("Computer").Text = Environment.MachineName;
        Find<TextBlock>("Hint").Text = "Files are saved in Downloads. If your phone cannot find this PC, put both on the same Wi-Fi and allow ARLU Receive in Windows Firewall.";
        Find<Button>("Accept").Click += delegate { Answer(true); };
        Find<Button>("Decline").Click += delegate { Answer(false); };
        Window.SourceInitialized += delegate { int dark = 1; DwmSetWindowAttribute(new WindowInteropHelper(Window).Handle, 20, ref dark, 4); };
        Window.Closed += delegate { Environment.Exit(0); };
        Ready();
        try { new Server(this).Start(); }
        catch (SocketException) { Say("Another app is already receiving", "Close LocalSend if it is open, then open ARLU Receive again."); }
        catch (Exception error) { Say("ARLU Receive could not start", error.Message); }
    }

    T Find<T>(string name) where T : class { return (T)Window.FindName(name); }
    void On(Action action) { Window.Dispatcher.BeginInvoke(action); }

    void Say(string title, string text) { heading.Text = title; detail.Text = text; choice.Visibility = progress.Visibility = Visibility.Collapsed; }
    void Ready() { Say("Ready to receive", "On your phone, save a PDF or a backup in ARLU and tap Send to PC."); }

    void Answer(bool accept) {
        // The window comes up on its own, so a click meant for whatever was there before must not count.
        if (asking == null || (DateTime.UtcNow - asked).TotalMilliseconds < 700) return;
        Offer offer = asking; asking = null;
        if (accept) Say("Receiving from " + offer.From, "Starting…"); else Ready();
        offer.Accepted = accept; offer.Answered.Set();
    }

    public void Ask(Offer offer) {
        On(delegate {
            asking = offer;
            var names = new List<string>(); foreach (Item item in offer.Files.Values) names.Add(item.Name + "  ·  " + Size(item.Size));
            Say(offer.From + (names.Count == 1 ? " wants to send a file" : " wants to send " + names.Count + " files"), String.Join("\n", names.GetRange(0, Math.Min(names.Count, 5))));
            choice.Visibility = Visibility.Visible;
            asked = DateTime.UtcNow;
            // Shown on top and flashed in the taskbar, but without the keyboard: a key typed elsewhere must not accept a file.
            IntPtr handle = new WindowInteropHelper(Window).Handle;
            if (Window.WindowState == WindowState.Minimized) ShowWindow(handle, 4);
            Window.Topmost = true; Window.Topmost = false;
            FlashWindow(handle, true);
        });
    }

    public void Withdrawn(Offer offer) {
        On(delegate { if (asking != offer) return; asking = null; Say("The phone stopped waiting", "Tap Send to PC in ARLU to try again."); });
    }

    public void Moving(Offer offer, Item item, long count) {
        On(delegate {
            Say("Receiving from " + offer.From, item.Name + "  ·  " + Size(count) + " of " + Size(item.Size));
            progress.Visibility = Visibility.Visible; done.ScaleX = item.Size == 0 ? 1 : (double)count / item.Size;
        });
    }

    public void Failed(Item item, string why) { On(delegate { Say(item.Name + " did not arrive", why); }); }

    public void Arrived(Item item, string path) {
        On(delegate {
            Say("Received", Path.GetFileName(path) + " is in Downloads.");
            var row = new DockPanel { Margin = new Thickness(0, 0, 0, 8) };
            var show = new Button { Content = "Show in folder", Height = 34, Padding = new Thickness(14, 0, 14, 0) };
            show.Click += delegate { System.Diagnostics.Process.Start("explorer.exe", "/select,\"" + path + "\""); };
            DockPanel.SetDock(show, Dock.Right); row.Children.Add(show);
            row.Children.Add(new TextBlock { Text = Path.GetFileName(path) + "  ·  " + Size(item.Size) + "  ·  " + DateTime.Now.ToString("h:mm tt"), VerticalAlignment = VerticalAlignment.Center, TextTrimming = TextTrimming.CharacterEllipsis });
            files.Children.Insert(0, row);
        });
    }

    static string Size(long bytes) {
        return bytes < 1024 ? bytes + " B" : bytes < 1048576 ? (bytes / 1024.0).ToString("0.#") + " KB" : (bytes / 1048576.0).ToString("0.#") + " MB";
    }
}

/// <summary>A reply that ends a request early.</summary>
sealed class Reply : Exception {
    public readonly int Code;
    public Reply(int code, string message) : base(message) { Code = code; }
}

sealed class Server {
    const int Port = 53317, MaxJson = 1 << 20, MaxHead = 1 << 14;
    readonly Screen screen; readonly object gate = new object(); readonly SemaphoreSlim places = new SemaphoreSlim(32);
    X509Certificate2 identity; string fingerprint; Offer current;

    public Server(Screen screen) { this.screen = screen; }

    public void Start() {
        identity = Identity(); fingerprint = Hash(identity.RawData);
        var listener = new TcpListener(IPAddress.Any, Port); listener.ExclusiveAddressUse = true; listener.Start();
        new Thread(delegate() {
            while (true) {
                TcpClient client;
                try { client = listener.AcceptTcpClient(); } catch (SocketException) { Thread.Sleep(200); continue; }
                if (!places.Wait(0)) { client.Close(); continue; }
                new Thread(delegate() { try { Serve(client); } catch (Exception) { } finally { client.Close(); places.Release(); } }) { IsBackground = true }.Start();
            }
        }) { IsBackground = true }.Start();
    }

    /// <summary>This computer's own certificate, made once and kept readable only by this Windows user.</summary>
    static X509Certificate2 Identity() {
        string folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "ARLU Receive"), file = Path.Combine(folder, "identity.bin");
        if (File.Exists(file)) try { return new X509Certificate2(ProtectedData.Unprotect(File.ReadAllBytes(file), null, DataProtectionScope.CurrentUser), "", X509KeyStorageFlags.UserKeySet); }
            catch (CryptographicException) { }
        using (RSA key = new RSACng(2048)) {
            var request = new CertificateRequest("CN=ARLU Receive", key, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
            using (X509Certificate2 made = request.CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddYears(20))) {
                byte[] pfx = made.Export(X509ContentType.Pfx, "");
                Directory.CreateDirectory(folder); File.WriteAllBytes(file, ProtectedData.Protect(pfx, null, DataProtectionScope.CurrentUser));
                return new X509Certificate2(pfx, "", X509KeyStorageFlags.UserKeySet);
            }
        }
    }

    static string Hash(byte[] data) { using (SHA256 sha = SHA256.Create()) return Hex(sha.ComputeHash(data)); }
    static string Hex(byte[] data) { return BitConverter.ToString(data).Replace("-", ""); }
    static string Secret() { var bytes = new byte[24]; using (var random = RandomNumberGenerator.Create()) random.GetBytes(bytes); return Hex(bytes); }

    /// <summary>One connection, one request.</summary>
    void Serve(TcpClient client) {
        client.ReceiveTimeout = client.SendTimeout = 15000;
        // Any certificate will do: what matters is that every request of a transfer comes with the same one.
        using (var stream = new SslStream(client.GetStream(), false, delegate { return true; })) {
            stream.AuthenticateAsServer(identity, true, SslProtocols.Tls12, false);
            string sender = stream.RemoteCertificate == null ? null : Hash(stream.RemoteCertificate.GetRawCertData());
            IPAddress address = ((IPEndPoint)client.Client.RemoteEndPoint).Address;
            int code = 200; object answer = null;
            try { answer = Handle(client, stream, sender, address); }
            catch (Reply reply) { code = reply.Code; answer = new Dictionary<string, object> { { "message", reply.Message } }; }
            byte[] body = answer == null ? new byte[0] : Encoding.UTF8.GetBytes(new JavaScriptSerializer().Serialize(answer));
            byte[] head = Encoding.ASCII.GetBytes("HTTP/1.1 " + code + (code == 200 ? " OK" : " Error") + "\r\nContent-Type: application/json\r\nContent-Length: " + body.Length + "\r\nConnection: close\r\n\r\n");
            stream.Write(head, 0, head.Length); stream.Write(body, 0, body.Length); stream.Flush();
        }
    }

    object Handle(TcpClient client, SslStream stream, string sender, IPAddress address) {
        var buffer = new byte[MaxHead]; int have = 0, end = -1;
        while (end < 0) {
            if (have == buffer.Length) throw new Reply(431, "Request too long");
            int read = stream.Read(buffer, have, buffer.Length - have);
            if (read == 0) throw new IOException();
            have += read;
            end = Encoding.ASCII.GetString(buffer, 0, have).IndexOf("\r\n\r\n", StringComparison.Ordinal);
        }
        string[] lines = Encoding.ASCII.GetString(buffer, 0, end).Split(new[] { "\r\n" }, StringSplitOptions.None), first = lines[0].Split(' ');
        if (first.Length != 3) throw new Reply(400, "Bad request");
        long length = 0;
        for (int i = 1; i < lines.Length; i++) {
            int colon = lines[i].IndexOf(':'); if (colon < 0) continue;
            string name = lines[i].Substring(0, colon).Trim(), value = lines[i].Substring(colon + 1).Trim();
            if (name.Equals("Content-Length", StringComparison.OrdinalIgnoreCase) && (!Int64.TryParse(value, out length) || length < 0)) throw new Reply(400, "Bad length");
            if (name.Equals("Transfer-Encoding", StringComparison.OrdinalIgnoreCase)) throw new Reply(411, "Length required");
        }
        var body = new Body(stream, buffer, end + 4, have - end - 4, length);
        string path = first[1], query = ""; int mark = path.IndexOf('?');
        if (mark >= 0) { query = path.Substring(mark + 1); path = path.Substring(0, mark); }
        switch (first[0] + " " + path) {
            case "GET /api/localsend/v2/info": return Info();
            case "POST /api/localsend/v2/register": Json(body); return Info();
            case "POST /api/localsend/v2/prepare-upload": return Prepare(client, Json(body), sender, address);
            case "POST /api/localsend/v2/upload": Upload(body, Query(query), sender, address); return null;
            case "POST /api/localsend/v2/cancel": Cancel(Query(query), sender, address); return null;
            default: throw new Reply(404, "Not found");
        }
    }

    object Info() {
        return new Dictionary<string, object> { { "alias", Environment.MachineName }, { "version", "2.0" }, { "deviceModel", "ARLU Receive" }, { "deviceType", "desktop" }, { "fingerprint", fingerprint }, { "download", false } };
    }

    object Prepare(TcpClient client, Dictionary<string, object> request, string sender, IPAddress address) {
        Dictionary<string, object> info = Part(request, "info"), files = Part(request, "files");
        if (sender == null || !sender.Equals(Text(info, "fingerprint", 100), StringComparison.OrdinalIgnoreCase)) throw new Reply(403, "The sender's certificate does not match");
        if (files.Count == 0 || files.Count > 200) throw new Reply(400, "No files");
        string alias = Text(info, "alias", 40), model = Text(info, "deviceModel", 40);
        var offer = new Offer { Sender = sender, Address = address, From = (alias == "" ? "A phone" : alias) + (model == "" ? "" : " on " + model), Session = Secret() };
        foreach (KeyValuePair<string, object> entry in files) {
            var file = entry.Value as Dictionary<string, object>; object size;
            if (file == null || !file.TryGetValue("size", out size)) throw new Reply(400, "Bad file");
            var item = new Item { Id = entry.Key, Name = SafeName(Text(file, "fileName", 1000)), Sha = Text(file, "sha256", 64), Token = Secret() };
            try { item.Size = Convert.ToInt64(size); } catch (Exception) { throw new Reply(400, "Bad file"); }
            if (item.Size < 0) throw new Reply(400, "Bad file");
            offer.Files[item.Id] = item;
        }
        lock (gate) {
            // A transfer the phone abandoned must not block the next one.
            if (current != null && !(current.Accepted && current.Uploading == 0 && (DateTime.UtcNow - current.Touched).TotalSeconds > 30)) throw new Reply(409, "Busy");
            current = offer;
        }
        screen.Ask(offer);
        DateTime limit = DateTime.UtcNow.AddSeconds(170);
        while (!offer.Answered.WaitOne(250)) {
            // The phone sends nothing while it waits, so anything to read means that it hung up.
            bool gone; try { gone = client.Client.Poll(0, SelectMode.SelectRead); } catch (Exception) { gone = true; }
            if (gone || DateTime.UtcNow > limit) { screen.Withdrawn(offer); Free(offer); throw new Reply(403, "Not answered"); }
        }
        if (!offer.Accepted) { Free(offer); throw new Reply(403, "Declined"); }
        offer.Touched = DateTime.UtcNow;
        var tokens = new Dictionary<string, object>(); foreach (Item item in offer.Files.Values) tokens[item.Id] = item.Token;
        return new Dictionary<string, object> { { "sessionId", offer.Session }, { "files", tokens } };
    }

    void Free(Offer offer) { lock (gate) if (current == offer) current = null; }

    Offer Session(Dictionary<string, string> query, string sender, IPAddress address) {
        string session; query.TryGetValue("sessionId", out session);
        if (current == null || !current.Accepted || current.Session != session || current.Sender != sender || !current.Address.Equals(address)) throw new Reply(403, "Unknown transfer");
        return current;
    }

    void Cancel(Dictionary<string, string> query, string sender, IPAddress address) { lock (gate) { Session(query, sender, address); current = null; } }

    void Upload(Body body, Dictionary<string, string> query, string sender, IPAddress address) {
        Offer offer; Item item; string id, token;
        lock (gate) {
            offer = Session(query, sender, address);
            query.TryGetValue("fileId", out id); query.TryGetValue("token", out token);
            if (id == null || !offer.Files.TryGetValue(id, out item) || item.Token != token || item.Started) throw new Reply(403, "Unknown file");
            if (body.Left != item.Size) throw new Reply(400, "The size differs from the one announced");
            item.Started = true; offer.Uploading++;
        }
        string folder = Downloads(), part = Path.Combine(folder, "ARLU " + Guid.NewGuid().ToString("N") + ".part");
        try {
            string sum;
            using (var sha = SHA256.Create()) using (var file = new FileStream(part, FileMode.CreateNew)) {
                var buffer = new byte[65536]; long count = 0; int told = -1, read;
                while ((read = body.Read(buffer, buffer.Length)) > 0) {
                    file.Write(buffer, 0, read); sha.TransformBlock(buffer, 0, read, null, 0); count += read;
                    int percent = (int)(count * 100 / Math.Max(1, item.Size));
                    if (percent != told) { told = percent; screen.Moving(offer, item, count); }
                }
                sha.TransformFinalBlock(buffer, 0, 0); sum = Hex(sha.Hash);
            }
            if (item.Sha != "" && !item.Sha.Equals(sum, StringComparison.OrdinalIgnoreCase)) throw new Reply(422, "The file arrived damaged");
            string path = Keep(part, folder, item.Name);
            screen.Arrived(item, path);
        } catch (Reply reply) { screen.Failed(item, reply.Message + "."); throw; }
        catch (Exception error) {
            screen.Failed(item, error is IOException && !(error.InnerException is SocketException) && body.Left == 0 ? error.Message : "The connection to the phone was lost, or the file could not be saved.");
            throw new Reply(500, "Not saved");
        } finally {
            try { File.Delete(part); } catch (IOException) { }
            lock (gate) {
                offer.Uploading--; item.Finished = true; offer.Touched = DateTime.UtcNow;
                bool all = true; foreach (Item other in offer.Files.Values) all &= other.Finished;
                if (all && current == offer) current = null;
            }
        }
    }

    /// <summary>Gives the finished file its name, adding a number rather than replacing one that is there.</summary>
    static string Keep(string part, string folder, string name) {
        for (int i = 1; ; i++) {
            string path = Path.Combine(folder, i == 1 ? name : Path.GetFileNameWithoutExtension(name) + " (" + i + ")" + Path.GetExtension(name));
            if (File.Exists(path) || Directory.Exists(path)) continue;
            try { File.Move(part, path); return path; } catch (IOException) { if (!File.Exists(path) || i > 999) throw; }
        }
    }

    /// <summary>A plain file name: no folders, nothing Windows treats specially.</summary>
    static string SafeName(string name) {
        name = name.Substring(name.LastIndexOfAny(new[] { '/', '\\' }) + 1);
        foreach (char bad in Path.GetInvalidFileNameChars()) name = name.Replace(bad, ' ');
        name = name.Trim(' ', '.');
        string extension = Path.GetExtension(name), stem = Path.GetFileNameWithoutExtension(name);
        if (extension.Length > 20) { stem = name; extension = ""; }
        if (stem.Length > 120) stem = stem.Substring(0, 120).Trim();
        if (stem == "") stem = "ARLU file";
        if (System.Text.RegularExpressions.Regex.IsMatch(stem, @"^(con|prn|aux|nul|com\d|lpt\d)(\..*)?$", System.Text.RegularExpressions.RegexOptions.IgnoreCase)) stem = "_" + stem;
        return stem + extension;
    }

    static Dictionary<string, object> Json(Body body) {
        if (body.Left > MaxJson) throw new Reply(413, "Too large");
        var data = new byte[body.Left]; int have = 0, read; var part = new byte[8192];
        while ((read = body.Read(part, part.Length)) > 0) { Buffer.BlockCopy(part, 0, data, have, read); have += read; }
        try {
            var map = new JavaScriptSerializer { MaxJsonLength = MaxJson, RecursionLimit = 20 }.DeserializeObject(Encoding.UTF8.GetString(data)) as Dictionary<string, object>;
            if (map != null) return map;
        } catch (ArgumentException) { } catch (InvalidOperationException) { }
        throw new Reply(400, "Bad request");
    }

    static Dictionary<string, object> Part(Dictionary<string, object> map, string key) {
        object value; map.TryGetValue(key, out value); var part = value as Dictionary<string, object>;
        if (part == null) throw new Reply(400, "Bad request");
        return part;
    }

    /// <summary>Text from the phone, without characters that could disguise it on screen.</summary>
    static string Text(Dictionary<string, object> map, string key, int most) {
        object value; map.TryGetValue(key, out value); var text = new StringBuilder();
        foreach (char c in value as string ?? "") {
            var kind = Char.GetUnicodeCategory(c);
            if (kind != System.Globalization.UnicodeCategory.Control && kind != System.Globalization.UnicodeCategory.Format) text.Append(c);
            if (text.Length == most) break;
        }
        return text.ToString().Trim();
    }

    static Dictionary<string, string> Query(string query) {
        var map = new Dictionary<string, string>();
        foreach (string pair in query.Split('&')) { int at = pair.IndexOf('='); if (at > 0) map[pair.Substring(0, at)] = Uri.UnescapeDataString(pair.Substring(at + 1).Replace('+', ' ')); }
        return map;
    }

    [DllImport("shell32.dll")] static extern int SHGetKnownFolderPath([MarshalAs(UnmanagedType.LPStruct)] Guid id, uint flags, IntPtr token, out IntPtr path);
    static string Downloads() {
        IntPtr text;
        if (SHGetKnownFolderPath(new Guid("374DE290-123F-4565-9164-39C4925E467B"), 0, IntPtr.Zero, out text) != 0) return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "Downloads");
        try { return Marshal.PtrToStringUni(text); } finally { Marshal.FreeCoTaskMem(text); }
    }
}

/// <summary>The body of a request: what came along with its head, then the rest of the stream.</summary>
sealed class Body {
    readonly Stream stream; readonly byte[] early; int at, ready;
    public long Left;
    public Body(Stream stream, byte[] early, int at, int ready, long length) { this.stream = stream; this.early = early; this.at = at; this.ready = ready; Left = length; }
    public int Read(byte[] into, int most) {
        if (Left == 0) return 0;
        most = (int)Math.Min(most, Left); int read;
        if (ready > 0) { read = Math.Min(most, ready); Buffer.BlockCopy(early, at, into, 0, read); at += read; ready -= read; }
        else { read = stream.Read(into, 0, most); if (read == 0) throw new IOException("The connection ended early"); }
        Left -= read; return read;
    }
}
