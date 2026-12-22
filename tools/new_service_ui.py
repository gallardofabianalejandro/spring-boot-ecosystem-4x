"""Selector de capacidades con ventana (SDD-004 s13). Uso: python tools/new_service_ui.py"""
import os
import shlex
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import capability_rules as rules

try:
    import tkinter as tk
    from tkinter import filedialog, messagebox, ttk
except ImportError:
    sys.exit("Falta tkinter. En Windows se instala con Python (opcion 'tcl/tk and IDLE'); en Linux: sudo apt install python3-tk")

ROOT = Path(__file__).resolve().parent.parent
SETTINGS = ROOT / "docs" / "settings-ecosistema.xml"
DEFAULT_VERSION = "2.28.0"


def docker_running():
    if not shutil.which("docker"):
        return False
    return subprocess.run(["docker", "info"], capture_output=True).returncode == 0


def docker_exe():
    p = Path(os.environ.get("ProgramFiles", r"C:\Program Files")) / "Docker" / "Docker" / "Docker Desktop.exe"
    return p if p.exists() else None


class App(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("Nuevo servicio - ecosistema Spring Boot")
        self.geometry("1200x900")
        self.minsize(900, 700)
        self.cat = rules.load()
        self.selected = set()
        self.vars, self.checks = {}, {}
        self.f = {k: tk.StringVar(value=v) for k, v in dict(
            group="com.miempresa", artifact="mi-servicio", package="com.miempresa.miservicio",
            version=DEFAULT_VERSION, out=str(Path.home())).items()}
        self.use_settings = tk.BooleanVar(value=SETTINGS.exists())
        self.do_verify = tk.BooleanVar(value=True)
        self.do_idea = tk.BooleanVar(value=True)
        self.running = False
        self._build()
        self.refresh()

    def _build(self):
        top = ttk.Frame(self, padding=8)
        top.pack(fill="x")
        for i, (label, key) in enumerate([("groupId", "group"), ("artifactId", "artifact"), ("package", "package"),
                                          ("version del molde", "version"), ("carpeta destino", "out")]):
            ttk.Label(top, text=label).grid(row=i, column=0, sticky="w")
            e = ttk.Entry(top, textvariable=self.f[key], width=60, state="readonly" if key == "package" else "normal")
            e.grid(row=i, column=1, sticky="we", padx=6, pady=1)
            self.f[key].trace_add("write", lambda *_: self.preview())
        for key in ("group", "artifact"):
            self.f[key].trace_add("write", lambda *_: self.f["package"].set(
                rules.derive_package(self.f["group"].get(), self.f["artifact"].get())))
        ttk.Button(top, text="Elegir...", command=self.pick_dir).grid(row=4, column=2)
        ttk.Checkbutton(top, text="usar docs/settings-ecosistema.xml (GitHub Packages)", variable=self.use_settings,
                        command=self.preview).grid(row=5, column=1, sticky="w")
        top.columnconfigure(1, weight=1)

        body = ttk.Frame(self, padding=8)
        body.pack(fill="x")
        cats = {}
        for cid, c in self.cat.items():
            cats.setdefault(c["category"], []).append(cid)
        for col, (cat, ids) in enumerate(cats.items()):
            box = ttk.LabelFrame(body, text=cat, padding=6)
            box.grid(row=col // 5, column=col % 5, sticky="nsew", padx=4, pady=4)
            for cid in ids:
                v = tk.BooleanVar()
                cb = ttk.Checkbutton(box, text=cid, variable=v, command=lambda x=cid: self.toggle(x))
                cb.pack(anchor="w")
                cb.bind("<Enter>", lambda _e, x=cid: self.describe(x))
                self.vars[cid], self.checks[cid] = v, cb
        for i in range(5):
            body.columnconfigure(i, weight=1)

        self.desc = ttk.Label(self, text="Pasa el mouse sobre una opcion para ver que hace.", foreground="#555",
                              wraplength=940, justify="left")
        self.desc.pack(fill="x", padx=8)
        self.info = ttk.Label(self, text="", foreground="#a33", wraplength=940, justify="left")
        self.info.pack(fill="x", padx=8)
        self.cmd = tk.Text(self, height=4, wrap="word", font=("Consolas", 9))
        self.cmd.pack(fill="x", padx=8, pady=4)
        bar = ttk.Frame(self, padding=8)
        bar.pack(fill="x")
        self.btn = ttk.Button(bar, text="Generar", command=self.generate)
        self.btn.pack(side="left")
        ttk.Checkbutton(bar, text="correr mvn verify al terminar (necesita Docker, tarda)", variable=self.do_verify).pack(side="left", padx=10)
        ttk.Checkbutton(bar, text="abrir en IntelliJ", variable=self.do_idea).pack(side="left")
        ttk.Button(bar, text="Copiar comando", command=self.copy).pack(side="left", padx=6)
        logf = ttk.Frame(self)
        logf.pack(fill="both", expand=True, padx=8, pady=(0, 8))
        self.log = tk.Text(logf, height=16, state="disabled", bg="#111", fg="#ddd", wrap="word", font=("Consolas", 10))
        sb = ttk.Scrollbar(logf, command=self.log.yview)
        self.log.config(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        self.log.pack(side="left", fill="both", expand=True)

    def pick_dir(self):
        d = filedialog.askdirectory(initialdir=self.f["out"].get())
        if d:
            self.f["out"].set(d)

    def choose(self, alts):
        win = tk.Toplevel(self)
        win.title("Elegi una opcion")
        win.transient(self)
        win.grab_set()
        ttk.Label(win, text="Esta capacidad necesita una de estas:", padding=8).pack()
        res = {"v": None}
        for a in alts:
            ttk.Button(win, text=a, command=lambda a=a: (res.__setitem__("v", a), win.destroy())).pack(fill="x", padx=12, pady=2)
        ttk.Button(win, text="Cancelar", command=win.destroy).pack(pady=8)
        self.wait_window(win)
        return res["v"]

    def choose_mode(self, cid):
        """Dialogo con los modos de una capacidad y que implica cada uno. Devuelve el id elegido o None."""
        modes = rules.auth_modes(self.cat, cid)
        win = tk.Toplevel(self)
        win.title(f"Modo de {cid}")
        win.geometry("760x560")
        win.transient(self)
        win.grab_set()
        ttk.Label(win, text="Como se va a autenticar la interfaz web? Elegi un modo y lee que implica:", padding=8).pack(anchor="w")
        pick = tk.StringVar(value=modes[0]["id"])
        text = tk.Text(win, wrap="word", height=18, font=("Segoe UI", 10), padx=8, pady=6)
        by_id = {m["id"]: m for m in modes}

        def show(mode_id):
            text.config(state="normal")
            text.delete("1.0", "end")
            text.insert("1.0", rules.describe_mode(by_id[mode_id]))
            text.config(state="disabled")

        for m in modes:
            ready = m.get("status") == "available"
            label = m["title"] + ("" if ready else "  (en desarrollo)")
            rb = ttk.Radiobutton(win, text=label, value=m["id"], variable=pick, command=lambda i=m["id"]: show(i))
            rb.pack(anchor="w", padx=16)
            rb.bind("<Enter>", lambda _e, i=m["id"]: show(i))
            if not ready:
                rb.state(["disabled"])
        res = {"v": None}
        bar = ttk.Frame(win, padding=8)
        bar.pack(side="bottom", fill="x")
        ttk.Button(bar, text="Cancelar", command=win.destroy).pack(side="right", padx=4)
        ttk.Button(bar, text="Usar este modo", command=lambda: (res.__setitem__("v", pick.get()), win.destroy())).pack(side="right")
        text.pack(fill="both", expand=True, padx=8, pady=4)
        show(modes[0]["id"])
        self.wait_window(win)
        return res["v"]

    def toggle(self, cid):
        try:
            if self.vars[cid].get():
                mode = None
                if rules.auth_modes(self.cat, cid):
                    mode = self.choose_mode(cid)
                    if mode is None:
                        self.info.config(text=f"No se marco {cid}: no elegiste un modo.")
                        return self.refresh()
                self.selected, added = rules.select(self.cat, self.selected, cid, self.choose)
                if mode and mode != cid:
                    self.selected, more = rules.select(self.cat, self.selected, mode, self.choose)
                    added += more
                self.info.config(text=("Se marcaron tambien: " + ", ".join(a for a in added if a != cid)) if len(added) > 1 else "")
            else:
                self.selected, removed = rules.deselect(self.cat, self.selected, cid)
                self.info.config(text=("Se desmarcaron tambien: " + ", ".join(r for r in removed if r != cid)) if len(removed) > 1 else "")
        except ValueError as e:
            self.info.config(text=str(e))
        self.refresh()

    def describe(self, cid):
        self.desc.config(text=rules.describe(self.cat, cid))

    def refresh(self):
        blocked = rules.conflicts_of(self.cat, self.selected)
        for cid, cb in self.checks.items():
            self.vars[cid].set(cid in self.selected)
            cb.state(["disabled"] if cid in blocked else ["!disabled"])
        if blocked:
            self.info.config(text=self.info.cget("text") or "Desactivadas: " + "; ".join(f"{k} ({v})" for k, v in blocked.items()))
        warn = "\n".join(w for w in (rules.security_warning(self.selected), rules.grpc_warning(self.selected)) if w)
        if warn:
            self.info.config(text=(self.info.cget("text") + "\n" if self.info.cget("text") else "") + warn)
        self.preview()

    def command(self):
        errs = rules.validate_names(self.f["group"].get(), self.f["artifact"].get(), self.f["package"].get())
        if not self.selected:
            errs.append("Tilda al menos una capacidad (core es la base).")
        return errs, rules.build_command(
            self.selected, self.cat, group_id=self.f["group"].get(), artifact_id=self.f["artifact"].get(),
            package=self.f["package"].get(), archetype_version=self.f["version"].get(),
            settings=(SETTINGS if self.use_settings.get() else None))

    def preview(self):
        if not hasattr(self, "cmd"):
            return
        _, c = self.command()
        self.cmd.delete("1.0", "end")
        self.cmd.insert("1.0", " ".join(shlex.quote(x) if " " in x else x for x in c))

    def copy(self):
        self.clipboard_clear()
        self.clipboard_append(self.cmd.get("1.0", "end").strip())

    def write(self, text):
        self.log.config(state="normal")
        self.log.insert("end", text)
        self.log.see("end")
        self.log.config(state="disabled")

    def hint(self, text):
        """Explica en castellano los fallos mas comunes a partir de la salida de Maven."""
        t = text.lower()
        if "valid docker environment" in t or "docker" in t and "cannot connect" in t:
            return "Docker Desktop esta apagado. Abrilo, espera a que diga 'running' y repeti."
        if "401" in t or "unauthorized" in t or "could not transfer artifact" in t:
            return "No pude bajar paquetes de GitHub Packages: revisa GH_PACKAGES_USER y GH_PACKAGES_TOKEN (y abri una terminal nueva)."
        if "address already in use" in t or "port is already allocated" in t:
            return "Un puerto esta ocupado (5432 u 8080): cerra lo que lo use y repeti."
        if "invalid target release" in t or "release version 25 not supported" in t:
            return "Maven no esta usando Java 25: revisa 'mvn -v' y JAVA_HOME."
        return "Mira las ultimas lineas de arriba para ver el motivo."

    def run_step(self, name, cmd, cwd):
        """Corre un paso mostrando la salida. Devuelve (ok, salida)."""
        self.after(0, self.write, f"\n=== {name} ===\n> {' '.join(cmd)}\n(en {cwd})\n")
        lines = []
        try:
            p = subprocess.Popen(cmd, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace")
        except OSError as e:
            self.after(0, self.write, f"No pude ejecutar: {e}\n")
            return False, str(e)
        for line in p.stdout:
            lines.append(line)
            self.after(0, self.write, line)
        return p.wait() == 0, "".join(lines[-200:])

    def fail(self, step, output):
        msg = f"Fallo el paso: {step}\n\n{self.hint(output)}"
        self.after(0, self.write, f"\n*** {msg}\n")
        self.after(0, lambda: messagebox.showerror("Algo fallo", msg))

    def finish(self):
        self.running = False
        self.btn.config(state="normal")

    def generate(self):
        if self.running:
            return
        errs, c = self.command()
        if errs:
            messagebox.showerror("Revisar", "\n".join(errs))
            return
        mvn = shutil.which("mvn") or shutil.which("mvn.cmd")
        if not mvn:
            messagebox.showerror("Falta Maven", "No encuentro 'mvn' en el PATH.")
            return
        idea = shutil.which("idea") or shutil.which("idea.cmd")
        if self.do_idea.get() and not idea:
            messagebox.showwarning("IntelliJ", "No encuentro el comando 'idea' en el PATH: genero y verifico, pero no lo abro.")
        c[0] = mvn
        out = self.f["out"].get()
        project = Path(out) / self.f["artifact"].get()
        verify, open_idea = self.do_verify.get(), self.do_idea.get() and bool(idea)
        skip_generate = (project / "pom.xml").exists()
        if skip_generate and not messagebox.askyesno(
                "El servicio ya existe",
                f"Ya hay un proyecto en:\n{project}\n\n"
                "¿Uso ese y sigo con los pasos que faltan (verify / IntelliJ), sin volver a generar?\n\n"
                "(Si elegis No, no toco nada: cambia el artifactId o borra esa carpeta.)"):
            return
        start_docker = False
        if verify and not docker_running():
            if not docker_exe():
                messagebox.showwarning("Docker", "No encuentro Docker Desktop instalado: sigo sin verificar.")
                verify = False
            elif messagebox.askyesno(
                    "Docker apagado",
                    "Docker Desktop esta apagado y mvn verify lo necesita.\n\n"
                    "¿Lo abro ahora y espero a que este listo? (puede tardar 1 o 2 minutos)"):
                start_docker = True
            else:
                verify = False
        self.running = True
        self.btn.config(state="disabled")

        def wait_docker():
            self.after(0, self.write, "\nAbriendo Docker Desktop y esperando a que este listo...\n")
            subprocess.Popen([str(docker_exe())])
            for _ in range(36):
                if docker_running():
                    self.after(0, self.write, "Docker listo.\n")
                    return True
                time.sleep(5)
            return False

        def run():
            try:
                if skip_generate:
                    self.after(0, self.write, f"\n=== 1. Generar ===\nSe omite: ya existe {project}\n")
                else:
                    ok, o = self.run_step("1. Generar", c, out)
                    if not ok:
                        return self.fail("Generar", o)
                if verify:
                    if start_docker and not wait_docker():
                        self.fail("Verificar", "valid docker environment")
                        self.after(0, self.write, "Docker no arranco en 3 minutos. Repeti cuando diga 'running': se reutiliza el servicio ya generado.\n")
                        return
                    if not docker_running():
                        self.fail("Verificar", "valid docker environment")
                        self.after(0, self.write, "No verifique: falta Docker. Al repetir se reutiliza el servicio ya generado.\n")
                        return
                    ok, o = self.run_step("2. mvn verify", [mvn, "verify"], str(project))
                    if not ok:
                        return self.fail("mvn verify", o)
                if open_idea:
                    ok, o = self.run_step("3. Abrir IntelliJ", [idea, str(project)], str(project))
                    if not ok:
                        return self.fail("Abrir IntelliJ", o)
                self.after(0, self.write, f"\nListo. Servicio en {project}\n")
            finally:
                self.after(0, self.finish)
        threading.Thread(target=run, daemon=True).start()


if __name__ == "__main__":
    App().mainloop()
