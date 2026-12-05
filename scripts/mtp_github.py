"""GitHub Contents API adapter for sanitized MTP events."""
import base64
import json
import re
from urllib.request import Request, urlopen
from urllib.error import HTTPError

class GitHubStore:
    def __init__(self, token, branch="main"):
        self.token = token
        self.branch = branch

    def request(self, path, method="GET", body=None):
        if not re.fullmatch(r"docs/continuity/events/MTP-[A-Z0-9-]+\.json", path):
            raise ValueError("Invalid event path")
        from urllib.parse import urlencode
        url = "https://api.github.com/repos/KozeiroKodak/Eleanor/contents/" + path
        if method == "GET":
            url += "?" + urlencode({"ref": self.branch})
        req = Request(url, data=None if body is None else json.dumps(body).encode(),
                      method=method, headers={"Authorization": "Bearer " + self.token,
                      "Accept": "application/vnd.github+json", "Content-Type": "application/json",
                      "X-GitHub-Api-Version": "2022-11-28"})
        with urlopen(req, timeout=30) as response:
            return json.load(response)

    def read(self, path):
        try:
            data = self.request(path)
        except HTTPError as exc:
            if exc.code == 404:
                return None
            raise
        return base64.b64decode(data["content"]).decode("utf-8")

    def create_if_absent(self, path, content):
        if self.read(path) is not None:
            return
        # No existing blob SHA: GitHub rejects updates to an existing file.
        self.request(path, "PUT", {"message": "docs: append MTP event",
                     "content": base64.b64encode(content.encode()).decode(),
                     "branch": self.branch})
