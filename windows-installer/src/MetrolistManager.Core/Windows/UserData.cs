using System.Runtime.Versioning;

namespace MetrolistManager.Core.Windows;

[SupportedOSPlatform("windows")]
public static class UserData
{
    /// <summary>Removes the directories Metrolist Desktop writes settings, downloads, caches and logs to.</summary>
    public static void Remove()
    {
        var home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile, Environment.SpecialFolderOption.DoNotVerify);
        if (home.Length == 0)
        {
            throw new ManagerException("Locate the user profile directory");
        }
        var paths = new List<string>
        {
            Path.Combine(EnvironmentOr("XDG_DATA_HOME", Path.Combine(home, ".local", "share")), "peekmusic"),
            Path.Combine(EnvironmentOr("XDG_STATE_HOME", Path.Combine(home, ".local", "state")), "peekmusic"),
            Path.Combine(EnvironmentOr("XDG_CACHE_HOME", Path.Combine(home, ".cache")), "peekmusic"),
            Path.Combine(EnvironmentOr("XDG_CONFIG_HOME", Path.Combine(home, ".config")), "peekmusic"),
            Path.Combine(home, ".peekmusic"),
        };
        if (Environment.GetEnvironmentVariable("LOCALAPPDATA") is { Length: > 0 } localAppData)
        {
            // PeekMusic: also remove the login profiles and caches the app keeps here. Upstream removes only WebView2.
            foreach (var name in new[] { "WebView2", "login-helper", "spotify-login-helper", "animated_artwork_cache", "cache" })
            {
                paths.Add(Path.Combine(localAppData, "PeekMusic", name));
            }
        }
        if (ManagerLog.DirectoryPath is { } managerLogs)
        {
            paths.Add(managerLogs);
        }
        var errors = new List<Exception>();
        foreach (var path in paths)
        {
            try
            {
                FileSystem.RemoveAll(path);
            }
            catch (Exception error) when (error is IOException or UnauthorizedAccessException)
            {
                errors.Add(ManagerException.Wrap($"Remove {path}", error));
            }
        }
        if (errors.Count != 0)
        {
            throw ManagerException.Join(errors[0], [.. errors.Skip(1)]);
        }
    }

    private static string EnvironmentOr(string name, string fallback) =>
        Environment.GetEnvironmentVariable(name) is { Length: > 0 } value ? value : fallback;
}
