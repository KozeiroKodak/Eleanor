package io.github.kozeirokodak.eleanor;

import java.util.Locale;

/** Policy for controlled read/write connector actions executed via connector-proxy. */
final class ConnectorActionPolicy {
    static final String OWNER_PREFIX = "KozeiroKodak/";
    static final int MAX_TITLE = 120;
    static final int MAX_BODY = 2000;
    static final int MAX_NOTE = 1000;

    enum Action {
        GITHUB_REPO_INFO("github_repo_info", false),
        GITHUB_LIST_ISSUES("github_list_issues", false),
        GITHUB_CREATE_ISSUE("github_create_issue", true),
        SUPABASE_MEMORY_STATUS("supabase_memory_status", false),
        SUPABASE_APPEND_NOTE("supabase_append_note", true);

        final String id;
        final boolean write;
        Action(String id, boolean write) { this.id = id; this.write = write; }
    }

    private ConnectorActionPolicy() {}

    static boolean isAllowedRepo(String repo) {
        if (repo == null) return false;
        String r = repo.trim();
        if (!r.startsWith(OWNER_PREFIX)) return false;
        String name = r.substring(OWNER_PREFIX.length());
        return !name.isEmpty() && !name.contains("..") && !name.contains("/")
            && name.matches("[A-Za-z0-9._-]{1,100}");
    }

    static String validate(Action action, String repo, String title, String body, boolean confirmed) {
        if (action == null) return "Ação inválida.";
        if (action.write && !confirmed) return "Ação de escrita exige confirmação explícita do usuário.";
        if (action == Action.GITHUB_REPO_INFO || action == Action.GITHUB_LIST_ISSUES || action == Action.GITHUB_CREATE_ISSUE) {
            if (!isAllowedRepo(repo)) return "Repositório fora do escopo permitido (" + OWNER_PREFIX + "*).";
        }
        if (action == Action.GITHUB_CREATE_ISSUE) {
            String t = title == null ? "" : title.trim();
            String b = body == null ? "" : body.trim();
            if (t.isEmpty() || t.length() > MAX_TITLE) return "Informe um título entre 1 e " + MAX_TITLE + " caracteres.";
            if (b.length() > MAX_BODY) return "Descrição excede " + MAX_BODY + " caracteres.";
        }
        if (action == Action.SUPABASE_APPEND_NOTE) {
            String n = body == null ? "" : body.trim();
            if (n.isEmpty() || n.length() > MAX_NOTE) return "Informe uma nota entre 1 e " + MAX_NOTE + " caracteres.";
        }
        return "";
    }

    static String preview(Action action, String repo, String title, String body) {
        if (action == Action.GITHUB_CREATE_ISSUE) {
            return "Ação de escrita no GitHub\nRepositório: " + repo.trim()
                + "\nTítulo: " + (title == null ? "" : title.trim())
                + "\nCorpo:\n" + (body == null || body.trim().isEmpty() ? "(vazio)" : body.trim());
        }
        if (action == Action.SUPABASE_APPEND_NOTE) {
            return "Ação de escrita no Supabase (eleonor_memory)\nNota:\n" + (body == null ? "" : body.trim());
        }
        return String.format(Locale.ROOT, "Ação de leitura: %s", action == null ? "desconhecida" : action.id);
    }
}
