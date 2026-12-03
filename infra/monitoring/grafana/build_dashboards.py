#!/usr/bin/env python3
"""Generates the Grafana dashboards of the surf-core monitoring stack (docs/monitoring.md).

    python infra/monitoring/grafana/build_dashboards.py

writes every dashboard to infra/monitoring/grafana/dashboards/<name>.json. Change the dashboards
here, not in the JSON files: one generator keeps the layout consistent (a row of stats on top,
time series below, the same variables and links everywhere). Python 3.9+, no dependencies.

Query shorthands (replaced in every expression and variable query):

    @NET    network="$network"
    @PAPER  network="$network", platform="paper", server=~"$server"
    @MINE   network="$network", platform="minestom", server=~"$server"
    @PROXY  network="$network", platform="velocity", server=~"$proxy"
    @MS     network="$network", platform="microservice"
    @SEL    network="$network", platform=~"$platform", server=~"$server"
"""

import json
import os

PROM = {"type": "prometheus", "uid": "prometheus"}
LOKI = {"type": "loki", "uid": "loki"}
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "dashboards")

SHORTHANDS = {
    "@NET": 'network="$network"',
    "@PAPER": 'network="$network", platform="paper", server=~"$server"',
    "@MINE": 'network="$network", platform="minestom", server=~"$server"',
    "@PROXY": 'network="$network", platform="velocity", server=~"$proxy"',
    "@MS": 'network="$network", platform="microservice"',
    "@SEL": 'network="$network", platform=~"$platform", server=~"$server"',
}


def q(expr):
    for key, value in SHORTHANDS.items():
        expr = expr.replace(key, value)
    return expr


RI = "$__rate_interval"

# ---- colours and thresholds -----------------------------------------------------------------------

GREEN, YELLOW, ORANGE, RED, BLUE, PURPLE = "green", "yellow", "orange", "red", "blue", "purple"


def steps(*pairs, base=GREEN):
    """Absolute thresholds: base colour, then (value, colour) pairs."""
    return {"mode": "absolute", "steps": [{"color": base, "value": None}] + [{"color": c, "value": v} for v, c in pairs]}


TPS_STEPS = steps((15, YELLOW), (18, GREEN), base=RED)
MSPT_STEPS = steps((40, YELLOW), (50, RED))
PERCENT_STEPS = steps((0.75, YELLOW), (0.9, RED))
UPDOWN_MAP = [{"type": "value", "options": {"0": {"text": "DOWN", "color": RED}, "1": {"text": "UP", "color": GREEN}}}]
UPDOWN_STEPS = steps((1, GREEN), base=RED)

# ---- variables --------------------------------------------------------------------------------------


def query_var(name, label, query, multi=False, include_all=False, hide=0):
    query = q(query)
    var = {
        "name": name,
        "label": label,
        "type": "query",
        "datasource": PROM,
        "definition": query,
        "query": {"query": query, "refId": "PrometheusVariableQueryEditor-VariableQuery"},
        "refresh": 2,
        "sort": 1,
        "multi": multi,
        "includeAll": include_all,
        "hide": hide,
        "current": {},
    }
    if include_all:
        var["allValue"] = ".*"
        var["current"] = {"selected": True, "text": ["All"], "value": ["$__all"]}
    return var


def textbox_var(name, label, description=""):
    return {"name": name, "label": label, "description": description, "type": "textbox", "query": "", "current": {"text": "", "value": ""}}


NETWORK = query_var("network", "Network", "label_values(up, network)")


def server_var(platform, name="server", label="Server"):
    return query_var(name, label, 'label_values(surf_core_build{@NET, platform="%s"}, server)' % platform, multi=True, include_all=True)


PLATFORM_VAR = query_var("platform", "Platform", "label_values(surf_core_build{@NET}, platform)", multi=True, include_all=True)
ANY_SERVER_VAR = query_var("server", "Server", 'label_values(surf_core_build{@NET, platform=~"$platform"}, server)', multi=True, include_all=True)

# ---- dashboard --------------------------------------------------------------------------------------

DASHBOARDS = []


class Board:
    def __init__(self, file, uid, title, description, variables, time="now-6h", refresh="30s", tags=()):
        self.file, self.uid, self.title, self.description = file, uid, title, description
        self.variables = [NETWORK] + list(variables)
        self.time, self.refresh, self.tags = time, refresh, ["surf-core"] + list(tags)
        self.panels = []
        self.x = self.y = self.row_height = 0
        DASHBOARDS.append(self)

    # layout: panels flow left to right and wrap at 24 columns
    def _place(self, panel, w, h):
        if self.x + w > 24:
            self.y += self.row_height
            self.x = self.row_height = 0
        panel["gridPos"] = {"x": self.x, "y": self.y, "w": w, "h": h}
        panel["id"] = len(self.panels) + 1
        self.x += w
        self.row_height = max(self.row_height, h)
        self.panels.append(panel)
        return panel

    def row(self, title):
        if self.x:
            self.y += self.row_height
        self.x = self.row_height = 0
        panel = {"type": "row", "title": title, "collapsed": False, "panels": []}
        self._place(panel, 24, 1)
        self.y += 1
        self.x = self.row_height = 0
        return self

    def add(self, panel, w=12, h=8):
        self._place(panel, w, h)
        return self

    def to_json(self):
        return {
            "uid": self.uid,
            "title": self.title,
            "description": self.description,
            "tags": self.tags,
            "editable": False,
            "graphTooltip": 1,
            "schemaVersion": 41,
            "version": 1,
            "time": {"from": self.time, "to": "now"},
            "refresh": self.refresh,
            "timezone": "browser",
            "fiscalYearStartMonth": 0,
            "liveNow": False,
            "annotations": {"list": [{
                "builtIn": 1, "datasource": {"type": "grafana", "uid": "-- Grafana --"}, "enable": True, "hide": True,
                "iconColor": "rgba(0, 211, 255, 1)", "name": "Annotations & Alerts", "type": "dashboard",
            }]},
            "links": [
                {"title": "Home", "type": "link", "icon": "dashboard", "url": "/d/surf-core-home",
                 "includeVars": False, "keepTime": True, "targetBlank": False, "tooltip": "Overview of the network", "tags": [], "asDropdown": False},
                {"title": "Dashboards", "type": "dashboards", "tags": ["surf-core"], "asDropdown": True,
                 "includeVars": False, "keepTime": True, "icon": "external link", "targetBlank": False, "tooltip": "", "url": ""},
            ],
            "templating": {"list": self.variables},
            "panels": self.panels,
        }


# ---- panels -----------------------------------------------------------------------------------------


def target(expr, legend="", ref="A", instant=False, fmt=None, interval=None):
    t = {"refId": ref, "datasource": PROM, "expr": q(expr), "legendFormat": legend, "range": not instant, "instant": instant}
    if fmt:
        t["format"] = fmt
    if interval:
        t["interval"] = interval
    return t


def targets_of(queries, instant=False, fmt=None, interval=None):
    out = []
    for index, item in enumerate(queries):
        expr, legend = item if isinstance(item, tuple) else (item, "")
        out.append(target(expr, legend, chr(ord("A") + index), instant, fmt, interval))
    return out


def stat(title, expr, unit="short", thresholds=None, decimals=None, description="", mappings=None, graph=True,
         color_mode="value", legend="", calc="lastNotNull", no_value="0"):
    defaults = {"unit": unit, "thresholds": thresholds or steps(), "color": {"mode": "thresholds"}, "noValue": no_value}
    if decimals is not None:
        defaults["decimals"] = decimals
    if mappings:
        defaults["mappings"] = mappings
    return {
        "type": "stat", "title": title, "description": description, "datasource": PROM,
        "targets": [target(expr, legend)],
        "fieldConfig": {"defaults": defaults, "overrides": []},
        "options": {
            "reduceOptions": {"calcs": [calc], "fields": "", "values": False},
            "colorMode": color_mode, "graphMode": "area" if graph else "none", "textMode": "auto",
            "justifyMode": "auto", "orientation": "auto", "wideLayout": True, "showPercentChange": False,
        },
    }


def timeseries(title, queries, unit="short", description="", stack=False, min_=None, max_=None, thresholds=None,
               legend_calcs=("lastNotNull", "max"), legend_table=False, fill=10, bars=False, interval=None, overrides=None,
               decimals=None, log=False):
    custom = {
        "drawStyle": "bars" if bars else "line", "lineWidth": 1, "fillOpacity": 70 if stack or bars else fill,
        "gradientMode": "opacity", "showPoints": "never", "spanNulls": 60000, "lineInterpolation": "smooth",
        "stacking": {"mode": "normal" if stack else "none", "group": "A"}, "axisSoftMin": 0,
        "thresholdsStyle": {"mode": "dashed" if thresholds else "off"},
    }
    if log:
        custom["scaleDistribution"] = {"type": "log", "log": 2}
    defaults = {"unit": unit, "custom": custom, "color": {"mode": "palette-classic"},
                "thresholds": thresholds or steps()}
    if min_ is not None:
        defaults["min"] = min_
    if max_ is not None:
        defaults["max"] = max_
    if decimals is not None:
        defaults["decimals"] = decimals
    panel = {
        "type": "timeseries", "title": title, "description": description, "datasource": PROM,
        "targets": targets_of(queries),
        "fieldConfig": {"defaults": defaults, "overrides": overrides or []},
        "options": {
            "legend": {"displayMode": "table" if legend_table else "list", "placement": "bottom" if not legend_table else "right",
                       "calcs": list(legend_calcs), "showLegend": True},
            "tooltip": {"mode": "multi", "sort": "desc"},
        },
    }
    if interval:
        panel["interval"] = interval
    return panel


def table(title, queries, description="", rename=None, units=None, hide=("Time",), overrides=None, sort=None, links=None):
    """Instant queries in table format, merged on their common labels."""
    organize = {"excludeByName": {name: True for name in hide}, "renameByName": rename or {}, "indexByName": {}}
    field_overrides = list(overrides or [])
    for column, unit in (units or {}).items():
        field_overrides.append({"matcher": {"id": "byName", "options": column}, "properties": [{"id": "unit", "value": unit}]})
    if links:
        for column, (link_title, url) in links.items():
            field_overrides.append({"matcher": {"id": "byName", "options": column},
                                    "properties": [{"id": "links", "value": [{"title": link_title, "url": url}]}]})
    panel = {
        "type": "table", "title": title, "description": description, "datasource": PROM,
        "targets": targets_of(queries, instant=True, fmt="table"),
        "transformations": [{"id": "merge", "options": {}}, {"id": "organize", "options": organize}],
        "fieldConfig": {"defaults": {"custom": {"align": "auto", "cellOptions": {"type": "auto"}, "filterable": True},
                                     "thresholds": steps()}, "overrides": field_overrides},
        "options": {"showHeader": True, "cellHeight": "sm", "footer": {"show": False, "reducer": ["sum"], "fields": ""}},
    }
    if sort:
        panel["options"]["sortBy"] = [{"displayName": sort[0], "desc": sort[1]}]
    return panel


def colored(column, thresholds, mappings=None, mode="color-background"):
    props = [{"id": "custom.cellOptions", "value": {"type": mode}}, {"id": "thresholds", "value": thresholds},
             {"id": "color", "value": {"mode": "thresholds"}}]
    if mappings:
        props.append({"id": "mappings", "value": mappings})
    return {"matcher": {"id": "byName", "options": column}, "properties": props}


def bargauge(title, queries, unit="short", description="", thresholds=None, instant=True, max_=None):
    defaults = {"unit": unit, "thresholds": thresholds or steps(base=BLUE), "color": {"mode": "thresholds"}, "min": 0}
    if max_ is not None:
        defaults["max"] = max_
    return {
        "type": "bargauge", "title": title, "description": description, "datasource": PROM,
        "targets": targets_of(queries, instant=instant),
        "fieldConfig": {"defaults": defaults, "overrides": []},
        "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                    "orientation": "horizontal", "displayMode": "gradient", "showUnfilled": True, "valueMode": "color",
                    "namePlacement": "left", "sizing": "auto", "minVizHeight": 12, "maxVizHeight": 24},
    }


def pie(title, queries, unit="short", description=""):
    return {
        "type": "piechart", "title": title, "description": description, "datasource": PROM,
        "targets": targets_of(queries, instant=True),
        "fieldConfig": {"defaults": {"unit": unit, "color": {"mode": "palette-classic"}}, "overrides": []},
        "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                    "pieType": "donut", "legend": {"displayMode": "table", "placement": "right", "values": ["value", "percent"], "showLegend": True},
                    "tooltip": {"mode": "single", "sort": "none"}, "displayLabels": []},
    }


def state_timeline(title, queries, description="", mappings=None, thresholds=None):
    return {
        "type": "state-timeline", "title": title, "description": description, "datasource": PROM,
        "targets": targets_of(queries),
        "fieldConfig": {"defaults": {"mappings": mappings or UPDOWN_MAP, "thresholds": thresholds or UPDOWN_STEPS,
                                     "color": {"mode": "thresholds"}, "custom": {"fillOpacity": 80, "lineWidth": 0}},
                        "overrides": []},
        "options": {"showValue": "never", "mergeValues": True, "alignValue": "left", "rowHeight": 0.85,
                    "legend": {"showLegend": False, "displayMode": "list", "placement": "bottom"}, "tooltip": {"mode": "single", "sort": "none"}},
    }


def logs(title, expr, description=""):
    return {
        "type": "logs", "title": title, "description": description, "datasource": LOKI,
        "targets": [{"refId": "A", "datasource": LOKI, "expr": q(expr), "queryType": "range"}],
        "options": {"showTime": True, "showLabels": False, "showCommonLabels": False, "wrapLogMessage": True,
                    "prettifyLogMessage": False, "enableLogDetails": True, "dedupStrategy": "none", "sortOrder": "Descending"},
    }


def loki_timeseries(title, queries, unit="short", description="", stack=True):
    panel = timeseries(title, [], unit, description, stack=stack, bars=True)
    panel["datasource"] = LOKI
    panel["targets"] = [{"refId": chr(ord("A") + i), "datasource": LOKI, "expr": q(e), "legendFormat": l, "queryType": "range"}
                        for i, (e, l) in enumerate(queries)]
    return panel


def text(title, content, mode="markdown"):
    return {"type": "text", "title": title, "options": {"mode": mode, "content": content, "code": {"language": "plaintext", "showLineNumbers": False, "showMiniMap": False}}}


def dashlist(title):
    return {"type": "dashlist", "title": title,
            "options": {"showStarred": False, "showRecentlyViewed": False, "showSearch": True, "showHeadings": False,
                        "includeVars": True, "keepTime": True, "maxItems": 30, "query": "", "tags": ["surf-core"], "folderUID": ""}}


def link(uid, title):
    return "[%s](/d/%s?var-network=${network}&${__url_time_range})" % (title, uid)


# =====================================================================================================
# Home
# =====================================================================================================

home = Board("home.json", "surf-core-home", "surf-core · Home",
             "Entry point: is the network healthy, how many play, what is firing, and links to every dashboard.",
             [], time="now-6h", tags=["overview"])
home.row("Network at a glance")
home.add(stat("Players online", "max(surf_core_network_players_online{@MS})", description="From the player sessions in Redis (microservice)."), 4, 4)
home.add(stat("Unique players today", "max(surf_core_unique_players_today{@MS})", graph=False), 3, 4)
home.add(stat("Servers up", 'sum(up{job="surf-core", @NET})', graph=False, description="Paper, Folia, Minestom and Velocity processes Prometheus scrapes successfully."), 3, 4)
home.add(stat("Servers down", 'count(up{job="surf-core", @NET} == 0) or vector(0)', thresholds=steps((1, RED)), graph=False, color_mode="background"), 3, 4)
home.add(stat("Microservice", 'max(up{job="surf-core-microservice", @NET})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, graph=False, color_mode="background", no_value="DOWN"), 3, 4)
home.add(stat("Lowest TPS (1m)", 'min(surf_core_paper_tps{@NET, platform="paper", window="1m"})', thresholds=TPS_STEPS, decimals=1, graph=False, no_value="-"), 4, 4)
home.add(stat("Firing alerts", 'count(ALERTS{alertstate="firing"}) or vector(0)', thresholds=steps((1, ORANGE)), graph=False, color_mode="background"), 4, 4)
home.add(stat("Redis", 'min(surf_core_redis_connected{@MS})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, graph=False, color_mode="background", no_value="-"), 3, 4)
home.add(stat("RabbitMQ", 'min(surf_core_rabbitmq_connected{@MS})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, graph=False, color_mode="background", no_value="-"), 3, 4)
home.add(stat("Database", 'min(surf_core_probe_up{@MS, target="database"})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, graph=False, color_mode="background", no_value="-"), 3, 4)
home.add(stat("Errors (1h)", 'sum(increase(surf_core_errors_captured_total{@NET}[1h])) or vector(0)', thresholds=steps((10, YELLOW), (100, RED)), decimals=0, graph=False), 3, 4)
home.add(stat("RPC failures (5m)", 'sum(rate(surf_core_rpc_client_seconds_count{@NET, outcome="failure"}[5m])) / sum(rate(surf_core_rpc_client_seconds_count{@NET}[5m]))', unit="percentunit", thresholds=steps((0.01, YELLOW), (0.05, RED)), decimals=2, graph=False, no_value="0"), 4, 4)
home.add(stat("Log lines dropped (1h)", 'sum(increase(surf_core_log_lines_dropped_total{@NET}[1h])) or vector(0)', thresholds=steps((1, ORANGE)), decimals=0, graph=False), 4, 4)
home.add(stat("Registered players", "max(surf_core_players_registered{@MS})", graph=False, no_value="-"), 4, 4)
home.row("Now")
home.add(timeseries("Players online", [
    ("max(surf_core_network_players_online{@MS})", "network"),
    ('sum(surf_core_players_online{@NET, platform="velocity"})', "through the proxies"),
    ("sum(surf_core_players_online{@NET} offset 1w)", "same time last week (all servers)"),
], overrides=[{"matcher": {"id": "byRegexp", "options": ".*last week.*"},
               "properties": [{"id": "custom.lineStyle", "value": {"fill": "dash", "dash": [10, 10]}}, {"id": "custom.fillOpacity", "value": 0}]}]), 12, 8)
home.add(table("Firing alerts", [('max by (alertname, severity, server, platform) (ALERTS{alertstate="firing"})', "")],
               description="Alerts currently firing in Prometheus (also sent to Discord).",
               hide=("Time", "Value"), rename={"alertname": "Alert"}), 12, 8)
home.add(table("Servers", [
    ('max by (server, platform, category) (up{job=~"surf-core|surf-core-microservice", @NET})', ""),
    ("sum by (server, platform, category) (surf_core_players_online{@NET})", ""),
    ('min by (server, platform, category) (surf_core_paper_tps{@NET, window="1m"})', ""),
    ('sum by (server, platform, category) (jvm_memory_used_bytes{@NET, area="heap"}) / sum by (server, platform, category) (jvm_memory_max_bytes{@NET, area="heap"} > 0)', ""),
    ("max by (server, platform, category) (process_cpu_usage{@NET})", ""),
    ("max by (server, platform, category) (process_uptime_seconds{@NET})", ""),
], description="Every process with its state. Click a server to open its JVM dashboard.",
    rename={"server": "Server", "platform": "Platform", "category": "Category", "Value #A": "Up", "Value #B": "Players",
            "Value #C": "TPS (1m)", "Value #D": "Heap", "Value #E": "CPU", "Value #F": "Uptime"},
    units={"Heap": "percentunit", "CPU": "percentunit", "Uptime": "s", "TPS (1m)": "none"},
    overrides=[colored("Up", UPDOWN_STEPS, UPDOWN_MAP), colored("TPS (1m)", TPS_STEPS), colored("Heap", PERCENT_STEPS, mode="color-text")],
    links={"Server": ("JVM of ${__data.fields.Server}",
                      "/d/surf-core-jvm?var-network=${network}&var-platform=${__data.fields.Platform}&var-server=${__data.fields.Server}&${__url_time_range}")},
    sort=("Players", True)), 16, 10)
home.add(text("Dashboards", "\n".join([
    "| Dashboard | What |", "|---|---|",
    "| %s | players, servers and traffic of the whole network |" % link("surf-core-network", "Network"),
    "| %s | online, unique, new, ping, client versions, logins, kicks |" % link("surf-core-players", "Players"),
    "| %s | Paper servers: TPS, MSPT, ticks, worlds, events |" % link("surf-core-server", "Server (Paper)"),
    "| %s | region TPS on Folia |" % link("surf-core-folia", "Folia"),
    "| %s | Minestom tick time, instances |" % link("surf-core-minestom", "Minestom"),
    "| %s | Velocity: backends, switches, kicks |" % link("surf-core-proxy", "Proxy"),
    "| %s | waiting players, transfers |" % link("surf-core-queue", "Queue"),
    "| %s | calls, latency, failures |" % link("surf-core-microservice-rpc", "Microservice and RPC"),
    "| %s | database, Redis, RabbitMQ |" % link("surf-core-data", "Data stores"),
    "| %s | chat, friends, clans, vanish, essentials |" % link("surf-core-gameplay", "Gameplay and social"),
    "| %s | heap, GC, CPU, memory, disk per process |" % link("surf-core-jvm", "JVM and resources"),
    "| %s | log volume, error search |" % link("surf-core-logs-errors", "Logs and errors"),
    "| %s | alerts and the monitoring stack |" % link("surf-core-stack", "Alerts and stack health"),
    "| %s | peaks, growth and headroom over weeks |" % link("surf-core-capacity", "Capacity and trends"),
])), 8, 10)
home.row("Activity")
home.add(timeseries("Joins and quits per minute", [
    ('sum(rate(surf_core_player_joins_total{@NET, platform="velocity"}[%s])) * 60' % RI, "joins"),
    ('-sum(rate(surf_core_player_quits_total{@NET, platform="velocity"}[%s])) * 60' % RI, "quits"),
], description="Network joins and quits, counted by the proxies.", bars=True), 8, 7)
home.add(timeseries("Errors per minute by platform", [
    ("sum by (platform) (rate(surf_core_errors_captured_total{@NET}[%s])) * 60" % RI, "{{platform}}"),
], stack=True), 8, 7)
home.add(timeseries("TPS (1m) per Paper server", [
    ('min by (server) (surf_core_paper_tps{@NET, platform="paper", window="1m"})', "{{server}}"),
], min_=0, max_=20, thresholds=TPS_STEPS, decimals=1), 8, 7)

# =====================================================================================================
# Network
# =====================================================================================================

network = Board("network.json", "surf-core-network", "surf-core · Network",
                "The whole network: players across servers and proxies, registered servers, traffic and versions.", [],
                tags=["network"])
network.row("Overview")
network.add(stat("Players online", "max(surf_core_network_players_online{@MS})"), 4, 4)
network.add(stat("Peak (range)", "max(surf_core_network_players_online{@MS})", calc="max", graph=False), 4, 4)
network.add(stat("Servers", "sum(surf_core_network_servers{@MS})", graph=False, description="Servers in the registry with a metrics address."), 4, 4)
network.add(stat("Proxies up", 'sum(up{job="surf-core", @NET, platform="velocity"})', graph=False), 4, 4)
network.add(stat("Unique addresses", "max(surf_core_network_unique_addresses{@MS})", graph=False, description="Distinct IP addresses among the online players."), 4, 4)
network.add(stat("Slots used", 'sum(surf_core_players_online{@NET, platform="velocity"}) / sum(surf_core_players_max{@NET, platform="velocity"})', unit="percentunit", thresholds=PERCENT_STEPS, graph=False, decimals=1), 4, 4)
network.row("Players")
network.add(timeseries("Players per server", [("sum by (backend) (surf_core_network_players_server{@MS}) > 0", "{{backend}}")], stack=True,
                       description="From the player sessions: where every online player currently is."), 12, 8)
network.add(timeseries("Players per proxy", [("sum by (proxy) (surf_core_network_players_proxy{@MS}) > 0", "{{proxy}}")], stack=True), 12, 8)
network.add(timeseries("Network joins, quits and logins per minute", [
    ('sum(rate(surf_core_player_joins_total{@NET, platform="velocity"}[%s])) * 60' % RI, "joins"),
    ('sum(rate(surf_core_player_quits_total{@NET, platform="velocity"}[%s])) * 60' % RI, "quits"),
    ('sum by (result) (rate(surf_core_player_logins_total{@NET, platform="velocity"}[%s])) * 60' % RI, "login {{result}}"),
]), 12, 8)
network.add(timeseries("Server switches per minute by target", [
    ("sum by (backend) (rate(surf_core_proxy_server_switches_total{@NET}[%s])) * 60" % RI, "{{backend}}"),
], stack=True), 12, 8)
network.row("Servers")
network.add(timeseries("Registered servers by platform", [("sum by (kind) (surf_core_network_servers{@MS})", "{{kind}}")], stack=True), 8, 8)
network.add(state_timeline("Servers up", [('max by (server) (up{job=~"surf-core|surf-core-microservice", @NET})', "{{server}}")]), 16, 8)
network.add(timeseries("Server-list pings per minute", [
    ("sum by (platform) (rate(surf_core_server_list_pings_total{@NET}[%s])) * 60" % RI, "{{platform}}"),
], description="The multiplayer screen pinging the network."), 8, 8)
network.add(table("Versions", [
    ("max by (server, platform, version) (surf_core_build{@NET})", ""),
], description="surf-core build of every process.", hide=("Time", "Value"), rename={"version": "surf-core"}), 8, 8)
network.add(table("Server software", [
    ("max by (server, platform, software, version) (surf_core_server_info{@NET})", ""),
], hide=("Time", "Value"), rename={"version": "Minecraft / proxy"}), 8, 8)

# =====================================================================================================
# Players
# =====================================================================================================

players = Board("players.json", "surf-core-players", "surf-core · Players",
                "Who plays: online, unique and new players, latency, client versions and brands, logins, kicks and disconnects.",
                [], time="now-24h", tags=["players"])
players.row("Overview")
players.add(stat("Online", "max(surf_core_network_players_online{@MS})"), 4, 4)
players.add(stat("Unique today", "max(surf_core_unique_players_today{@MS})", graph=False), 4, 4)
players.add(stat("New today", "max(surf_core_players_new_today{@MS})", graph=False, description="First seen since midnight UTC."), 4, 4)
players.add(stat("Registered", "max(surf_core_players_registered{@MS})", graph=False), 4, 4)
players.add(stat("Average ping", 'avg(surf_core_player_ping_milliseconds{@NET, platform="velocity", stat="avg"})', unit="ms", thresholds=steps((100, YELLOW), (200, RED)), decimals=0), 4, 4)
players.add(stat("Vanished", 'sum(surf_core_vanished_players{@NET, platform=~"paper|minestom"})', graph=False), 4, 4)
players.row("Online")
players.add(timeseries("Players online", [
    ("max(surf_core_network_players_online{@MS})", "now"),
    ("max(surf_core_network_players_online{@MS} offset 1d)", "yesterday"),
    ("max(surf_core_network_players_online{@MS} offset 1w)", "last week"),
], overrides=[{"matcher": {"id": "byRegexp", "options": "yesterday|last week"},
               "properties": [{"id": "custom.lineStyle", "value": {"fill": "dash", "dash": [10, 10]}}, {"id": "custom.fillOpacity", "value": 0}]}]), 12, 8)
players.add(timeseries("Players per game server", [('sum by (server) (surf_core_players_online{@NET, platform=~"paper|minestom"}) > 0', "{{server}}")], stack=True), 12, 8)
players.add(timeseries("Unique and new players today", [
    ("max(surf_core_unique_players_today{@MS})", "unique today"),
    ("max(surf_core_players_new_today{@MS})", "new today"),
]), 12, 8)
players.add(timeseries("Ping (proxies)", [
    ('avg(surf_core_player_ping_milliseconds{@NET, platform="velocity", stat="avg"})', "average"),
    ('avg(surf_core_player_ping_milliseconds{@NET, platform="velocity", stat="p50"})', "median"),
    ('max(surf_core_player_ping_milliseconds{@NET, platform="velocity", stat="max"})', "worst"),
], unit="ms"), 12, 8)
players.row("Clients")
players.add(pie("Client versions", [("sum by (version) (surf_core_players_client_version{@NET}) > 0", "{{version}}")]), 8, 9)
players.add(pie("Client brands", [("sum by (brand) (surf_core_players_client_brand{@NET}) > 0", "{{brand}}")],
                description="Reduced to a fixed list (vanilla, fabric, forge, lunar, …); everything else is other."), 8, 9)
players.add(timeseries("Client versions over time", [("sum by (version) (surf_core_players_client_version{@NET}) > 0", "{{version}}")], stack=True), 8, 9)
players.row("Connections")
players.add(timeseries("Joins and quits per minute", [
    ('sum(rate(surf_core_player_joins_total{@NET, platform="velocity"}[%s])) * 60' % RI, "joins"),
    ('-sum(rate(surf_core_player_quits_total{@NET, platform="velocity"}[%s])) * 60' % RI, "quits"),
], bars=True), 8, 8)
players.add(timeseries("Login results per minute", [
    ("sum by (platform, result) (rate(surf_core_player_logins_total{@NET}[%s])) * 60" % RI, "{{platform}} {{result}}"),
]), 8, 8)
players.add(timeseries("Joins denied by requirement", [
    ("sum by (requirement) (increase(surf_core_join_denials_total{@NET}[%s]))" % RI, "{{requirement}}"),
], stack=True, bars=True), 8, 8)
players.add(timeseries("Kicks by cause", [
    ("sum by (cause) (increase(surf_core_player_kicks_total{@NET}[%s]))" % RI, "{{cause}}"),
], stack=True, bars=True, description="Paper kick causes (timeout, plugin, flying, …)."), 8, 8)
players.add(timeseries("Disconnects by login state", [
    ("sum by (status) (increase(surf_core_player_disconnects_total{@NET}[%s]))" % RI, "{{status}}"),
], stack=True, bars=True, description="Velocity: successful_login is a normal quit, the others ended the login early."), 8, 8)
players.add(timeseries("Deaths per minute", [
    ('sum by (server) (rate(surf_core_player_deaths_total{@NET}[%s])) * 60' % RI, "{{server}}"),
], stack=True), 8, 8)

# =====================================================================================================
# Server (Paper)
# =====================================================================================================

server = Board("server.json", "surf-core-server", "surf-core · Server (Paper)",
               "Paper and Folia servers: tick rate, tick times, worlds, server events, plugins. JVM details in \"JVM and resources\".",
               [server_var("paper")], time="now-3h", tags=["server"])
server.row("Overview")
server.add(stat("Players", "sum(surf_core_players_online{@PAPER})"), 4, 4)
server.add(stat("Lowest TPS (1m)", 'min(surf_core_paper_tps{@PAPER, window="1m"})', thresholds=TPS_STEPS, decimals=1), 4, 4)
server.add(stat("Worst MSPT (avg)", 'max(surf_core_paper_mspt{@PAPER, stat="avg"})', unit="ms", thresholds=MSPT_STEPS, decimals=1, no_value="Folia"), 4, 4)
server.add(stat("Heap used", 'max(sum by (server) (jvm_memory_used_bytes{@PAPER, area="heap"}) / sum by (server) (jvm_memory_max_bytes{@PAPER, area="heap"} > 0))', unit="percentunit", thresholds=PERCENT_STEPS, decimals=0), 4, 4)
server.add(stat("Loaded chunks", "sum(surf_core_world_chunks_loaded{@PAPER})"), 4, 4)
server.add(stat("Entities", "sum(surf_core_world_entities{@PAPER})"), 4, 4)
server.row("Tick")
server.add(timeseries("TPS (1m)", [('min by (server) (surf_core_paper_tps{@PAPER, window="1m"})', "{{server}}")], min_=0, max_=20, thresholds=TPS_STEPS, decimals=1,
                      description="On Folia: the slowest region."), 12, 8)
server.add(timeseries("MSPT (last 100 ticks)", [
    ('max by (server) (surf_core_paper_mspt{@PAPER, stat="avg"})', "{{server}} avg"),
    ('max by (server) (surf_core_paper_mspt{@PAPER, stat="p95"})', "{{server}} p95"),
], unit="ms", thresholds=MSPT_STEPS, description="Paper only: Folia has no server-wide tick times."), 12, 8)
server.add(timeseries("Tick duration percentiles", [
    ("histogram_quantile(0.5, sum by (le, server) (rate(surf_core_paper_tick_seconds_bucket{@PAPER}[%s])))" % RI, "{{server}} p50"),
    ("histogram_quantile(0.95, sum by (le, server) (rate(surf_core_paper_tick_seconds_bucket{@PAPER}[%s])))" % RI, "{{server}} p95"),
    ("histogram_quantile(0.99, sum by (le, server) (rate(surf_core_paper_tick_seconds_bucket{@PAPER}[%s])))" % RI, "{{server}} p99"),
], unit="s", thresholds=steps((0.05, RED)), description="Every tick, from ServerTickEndEvent (Paper only)."), 12, 8)
server.add(timeseries("Ticks over 50 ms per minute", [
    ('(sum by (server) (rate(surf_core_paper_tick_seconds_count{@PAPER}[%s])) - sum by (server) (rate(surf_core_paper_tick_seconds_bucket{@PAPER, le="0.05"}[%s]))) * 60' % (RI, RI), "{{server}}"),
], description="Ticks that took longer than the 50 ms budget of 20 TPS."), 12, 8)
server.row("Worlds")
server.add(timeseries("Loaded chunks per world", [("sum by (server, world) (surf_core_world_chunks_loaded{@PAPER})", "{{server}} {{world}}")]), 8, 8)
server.add(timeseries("Entities per world", [("sum by (server, world) (surf_core_world_entities{@PAPER})", "{{server}} {{world}}")]), 8, 8)
server.add(timeseries("Tile entities per world", [("sum by (server, world) (surf_core_world_tile_entities{@PAPER})", "{{server}} {{world}}")]), 8, 8)
server.add(timeseries("Chunk loads per second", [
    ("sum by (server, kind) (rate(surf_core_world_chunk_loads_total{@PAPER}[%s]))" % RI, "{{server}} {{kind}}"),
], description="generated: new chunks (world generation, expensive); loaded: read from disk."), 8, 8)
server.add(timeseries("Entity spawns per second by reason", [
    ("topk(10, sum by (reason) (rate(surf_core_entity_spawns_total{@PAPER}[%s])))" % RI, "{{reason}}"),
], stack=True), 8, 8)
server.add(timeseries("Players per world", [("sum by (server, world) (surf_core_world_players{@PAPER}) > 0", "{{server}} {{world}}")], stack=True), 8, 8)
server.row("Events")
server.add(timeseries("Commands per minute", [("sum by (server, kind) (rate(surf_core_player_commands_total{@PAPER}[%s])) * 60" % RI, "{{server}} {{kind}}")]), 8, 8)
server.add(timeseries("Logins, deaths and kicks per minute", [
    ("sum by (result) (rate(surf_core_player_logins_total{@PAPER}[%s])) * 60" % RI, "login {{result}}"),
    ("sum(rate(surf_core_player_deaths_total{@PAPER}[%s])) * 60" % RI, "deaths"),
    ("sum by (cause) (rate(surf_core_player_kicks_total{@PAPER}[%s])) * 60" % RI, "kick {{cause}}"),
]), 8, 8)
server.add(timeseries("Scheduler and distances", [
    ("max by (server) (surf_core_paper_scheduler_pending_tasks{@PAPER})", "{{server}} pending tasks"),
    ("max by (server) (surf_core_paper_view_distance{@PAPER})", "{{server}} view distance"),
    ("max by (server) (surf_core_paper_simulation_distance{@PAPER})", "{{server}} simulation distance"),
]), 8, 8)
server.row("Plugins and features")
server.add(table("Plugins", [("max by (server, plugin, version) (surf_core_server_plugin_info{@PAPER})", "")], hide=("Time", "Value")), 12, 9)
server.add(table("Disabled features", [("max by (server, feature) (surf_core_feature_enabled{@PAPER}) == 0", "")], hide=("Time", "Value"),
                 description="Features switched off by the feature switch on these servers."), 6, 9)
server.add(timeseries("Errors by plugin", [("sum by (plugin) (increase(surf_core_errors_captured_total{@PAPER}[%s]))" % RI, "{{plugin}}")], stack=True, bars=True), 6, 9)
server.row("Logs")
server.add(logs("Warnings and errors", '{@PAPER, level=~"WARN|ERROR|FATAL"}'), 24, 10)

# =====================================================================================================
# Folia
# =====================================================================================================

folia = Board("folia.json", "surf-core-folia", "surf-core · Folia",
              "Folia servers: TPS of the slowest region (global region and every player's region), worlds and chunk generation.",
              [query_var("server", "Server", 'label_values(surf_core_paper_folia{@NET, platform="paper"}, server)', multi=True, include_all=True)],
              time="now-3h", tags=["server"])
folia.row("Overview")
folia.add(stat("Players", "sum(surf_core_players_online{@PAPER})"), 4, 4)
folia.add(stat("Slowest region now", 'min(surf_core_paper_tps{@PAPER, window="now"})', thresholds=TPS_STEPS, decimals=1), 4, 4)
folia.add(stat("TPS 1m", 'min(surf_core_paper_tps{@PAPER, window="1m"})', thresholds=TPS_STEPS, decimals=1, graph=False), 4, 4)
folia.add(stat("TPS 15m", 'min(surf_core_paper_tps{@PAPER, window="15m"})', thresholds=TPS_STEPS, decimals=1, graph=False), 4, 4)
folia.add(stat("Tracked regions", "sum(surf_core_folia_tracked_regions{@PAPER})", graph=False, description="The global region plus one entry per online player, each beating once per second."), 4, 4)
folia.add(stat("Loaded chunks", "sum(surf_core_world_chunks_loaded{@PAPER})"), 4, 4)
folia.row("Region TPS")
folia.add(timeseries("TPS of the slowest region", [
    ('min by (server) (surf_core_paper_tps{@PAPER, window="now"})', "{{server}} now"),
    ('min by (server) (surf_core_paper_tps{@PAPER, window="1m"})', "{{server}} 1m"),
    ('min by (server) (surf_core_paper_tps{@PAPER, window="5m"})', "{{server}} 5m"),
    ('min by (server) (surf_core_paper_tps{@PAPER, window="15m"})', "{{server}} 15m"),
], min_=0, max_=20, thresholds=TPS_STEPS, decimals=1), 16, 9)
folia.add(timeseries("Players", [("sum by (server) (surf_core_players_online{@PAPER})", "{{server}}")]), 8, 9)
folia.row("Worlds")
folia.add(timeseries("Loaded chunks per world", [("sum by (server, world) (surf_core_world_chunks_loaded{@PAPER})", "{{server}} {{world}}")]), 8, 8)
folia.add(timeseries("Entities per world", [("sum by (server, world) (surf_core_world_entities{@PAPER})", "{{server}} {{world}}")]), 8, 8)
folia.add(timeseries("Chunk loads per second", [("sum by (server, kind) (rate(surf_core_world_chunk_loads_total{@PAPER}[%s]))" % RI, "{{server}} {{kind}}")]), 8, 8)
folia.row("Resources")
folia.add(timeseries("Heap used", [('sum by (server) (jvm_memory_used_bytes{@PAPER, area="heap"})', "{{server}}")], unit="bytes"), 8, 8)
folia.add(timeseries("CPU (process)", [("max by (server) (process_cpu_usage{@PAPER})", "{{server}}")], unit="percentunit"), 8, 8)
folia.add(timeseries("Errors by plugin", [("sum by (plugin) (increase(surf_core_errors_captured_total{@PAPER}[%s]))" % RI, "{{plugin}}")], stack=True, bars=True), 8, 8)
folia.add(logs("Warnings and errors", '{@PAPER, level=~"WARN|ERROR|FATAL"}'), 24, 9)

# =====================================================================================================
# Minestom
# =====================================================================================================

minestom = Board("minestom.json", "surf-core-minestom", "surf-core · Minestom",
                 "Minestom servers: tick time, instances, chunks, entities and events.", [server_var("minestom")], time="now-3h", tags=["server"])
minestom.row("Overview")
minestom.add(stat("Players", "sum(surf_core_players_online{@MINE})"), 4, 4)
minestom.add(stat("Tick p95", "histogram_quantile(0.95, sum by (le) (rate(surf_core_minestom_tick_seconds_bucket{@MINE}[5m])))", unit="s", thresholds=steps((0.04, YELLOW), (0.05, RED)), decimals=3), 4, 4)
minestom.add(stat("Last tick", "max(surf_core_minestom_tick_last_milliseconds{@MINE})", unit="ms", thresholds=MSPT_STEPS, decimals=1), 4, 4)
minestom.add(stat("Instances", "sum(surf_core_minestom_instances{@MINE})", graph=False), 4, 4)
minestom.add(stat("Chunks", "sum(surf_core_minestom_chunks_loaded{@MINE})"), 4, 4)
minestom.add(stat("Entities", "sum(surf_core_minestom_entities{@MINE})"), 4, 4)
minestom.row("Tick")
minestom.add(timeseries("Tick duration percentiles", [
    ("histogram_quantile(0.5, sum by (le, server) (rate(surf_core_minestom_tick_seconds_bucket{@MINE}[%s])))" % RI, "{{server}} p50"),
    ("histogram_quantile(0.95, sum by (le, server) (rate(surf_core_minestom_tick_seconds_bucket{@MINE}[%s])))" % RI, "{{server}} p95"),
    ("histogram_quantile(0.99, sum by (le, server) (rate(surf_core_minestom_tick_seconds_bucket{@MINE}[%s])))" % RI, "{{server}} p99"),
], unit="s", thresholds=steps((0.05, RED))), 12, 8)
minestom.add(timeseries("Average tick", [
    ("sum by (server) (rate(surf_core_minestom_tick_seconds_sum{@MINE}[%s])) / sum by (server) (rate(surf_core_minestom_tick_seconds_count{@MINE}[%s]))" % (RI, RI), "{{server}}"),
], unit="s"), 12, 8)
minestom.row("Content")
minestom.add(timeseries("Players", [("sum by (server) (surf_core_players_online{@MINE})", "{{server}}")]), 8, 8)
minestom.add(timeseries("Chunks and entities", [
    ("sum by (server) (surf_core_minestom_chunks_loaded{@MINE})", "{{server}} chunks"),
    ("sum by (server) (surf_core_minestom_entities{@MINE})", "{{server}} entities"),
]), 8, 8)
minestom.add(timeseries("Events per minute", [
    ("sum by (server) (rate(surf_core_player_commands_total{@MINE}[%s])) * 60" % RI, "{{server}} commands"),
    ("sum by (server) (rate(surf_core_player_logins_total{@MINE}[%s])) * 60" % RI, "{{server}} logins"),
    ("sum by (server) (rate(surf_core_player_deaths_total{@MINE}[%s])) * 60" % RI, "{{server}} deaths"),
]), 8, 8)
minestom.add(logs("Warnings and errors", '{@MINE, level=~"WARN|ERROR|FATAL"}'), 24, 9)

# =====================================================================================================
# Proxy
# =====================================================================================================

proxy = Board("proxy.json", "surf-core-proxy", "surf-core · Proxy",
              "Velocity proxies: players, backends (reachability, ping, players), switches, kicks and logins.",
              [server_var("velocity", "proxy", "Proxy")], tags=["proxy"])
proxy.row("Overview")
proxy.add(stat("Players", "sum(surf_core_players_online{@PROXY})"), 4, 4)
proxy.add(stat("Slots used", "sum(surf_core_players_online{@PROXY}) / sum(surf_core_players_max{@PROXY})", unit="percentunit", thresholds=PERCENT_STEPS, decimals=1, graph=False), 4, 4)
proxy.add(stat("Backends up", "count(max by (backend) (surf_core_proxy_backend_up{@PROXY}) == 1) or vector(0)", graph=False), 4, 4)
proxy.add(stat("Backends down", "count(max by (backend) (surf_core_proxy_backend_up{@PROXY}) == 0) or vector(0)", thresholds=steps((1, RED)), color_mode="background", graph=False), 4, 4)
proxy.add(stat("Logins / min", 'sum(rate(surf_core_player_logins_total{@PROXY, result="allowed"}[5m])) * 60', decimals=1), 4, 4)
proxy.add(stat("Average ping", 'avg(surf_core_player_ping_milliseconds{@PROXY, stat="avg"})', unit="ms", thresholds=steps((100, YELLOW), (200, RED)), decimals=0), 4, 4)
proxy.row("Backends")
proxy.add(timeseries("Players per backend", [("max by (backend) (surf_core_proxy_backend_players{@PROXY}) > 0", "{{backend}}")], stack=True), 12, 8)
proxy.add(state_timeline("Backend reachable", [("min by (backend) (surf_core_proxy_backend_up{@PROXY})", "{{backend}}")],
                         description="Status ping from the proxy every 30 seconds."), 12, 8)
proxy.add(timeseries("Backend ping (status ping round trip)", [("max by (backend) (surf_core_proxy_backend_ping_seconds{@PROXY})", "{{backend}}")], unit="s"), 12, 8)
proxy.add(timeseries("Kicks from backends per minute", [("sum by (backend) (rate(surf_core_proxy_backend_kicks_total{@PROXY}[%s])) * 60" % RI, "{{backend}}")], stack=True), 12, 8)
proxy.row("Connections")
proxy.add(timeseries("Players per proxy", [("sum by (server) (surf_core_players_online{@PROXY})", "{{server}}")]), 8, 8)
proxy.add(timeseries("Joins, quits and switches per minute", [
    ("sum(rate(surf_core_player_joins_total{@PROXY}[%s])) * 60" % RI, "joins"),
    ("sum(rate(surf_core_player_quits_total{@PROXY}[%s])) * 60" % RI, "quits"),
    ("sum(rate(surf_core_proxy_server_switches_total{@PROXY}[%s])) * 60" % RI, "switches"),
]), 8, 8)
proxy.add(timeseries("Login results and disconnects", [
    ("sum by (result) (increase(surf_core_player_logins_total{@PROXY}[%s]))" % RI, "login {{result}}"),
    ('sum by (status) (increase(surf_core_player_disconnects_total{@PROXY, status!="successful_login"}[%s]))' % RI, "ended early: {{status}}"),
    ("sum by (requirement) (increase(surf_core_join_denials_total{@PROXY}[%s]))" % RI, "denied: {{requirement}}"),
], bars=True, stack=True), 8, 8)
proxy.add(timeseries("Commands and server-list pings per minute", [
    ("sum by (kind) (rate(surf_core_player_commands_total{@PROXY}[%s])) * 60" % RI, "commands ({{kind}})"),
    ("sum(rate(surf_core_server_list_pings_total{@PROXY}[%s])) * 60" % RI, "server-list pings"),
]), 8, 8)
proxy.add(timeseries("RPC calls per second", [("sum by (service) (rate(surf_core_rpc_client_seconds_count{@PROXY}[%s]))" % RI, "{{service}}")], stack=True), 8, 8)
proxy.add(timeseries("Heap and CPU", [
    ('sum by (server) (jvm_memory_used_bytes{@PROXY, area="heap"}) / sum by (server) (jvm_memory_max_bytes{@PROXY, area="heap"} > 0)', "{{server}} heap"),
    ("max by (server) (process_cpu_usage{@PROXY})", "{{server}} cpu"),
], unit="percentunit", max_=1), 8, 8)
proxy.add(table("Plugins", [("max by (server, plugin, version) (surf_core_server_plugin_info{@PROXY})", "")], hide=("Time", "Value")), 12, 8)
proxy.add(logs("Warnings and errors", '{network="$network", platform="velocity", server=~"$proxy", level=~"WARN|ERROR|FATAL"}'), 12, 8)

# =====================================================================================================
# Queue
# =====================================================================================================

queue = Board("queue.json", "surf-core-queue", "surf-core · Queue",
              "The queues the proxies run: players waiting, wait times and transfer results.",
              [query_var("queue", "Queue", 'label_values(surf_core_queue_length{@NET, platform="velocity"}, queue)', multi=True, include_all=True)],
              tags=["queue"])
QSEL = '@NET, platform="velocity", queue=~"$queue"'
queue.row("Overview")
queue.add(stat("Waiting", "sum(max by (queue) (surf_core_queue_length{%s}))" % QSEL), 6, 4)
queue.add(stat("Transfers / min", 'sum(rate(surf_core_queue_transfers_total{%s, result="success"}[5m])) * 60' % QSEL, decimals=1), 6, 4)
queue.add(stat("Failed transfers (1h)", 'sum(increase(surf_core_queue_transfers_total{%s, result="failure"}[1h])) or vector(0)' % QSEL, thresholds=steps((1, YELLOW), (20, RED)), decimals=0, graph=False), 6, 4)
queue.add(stat("Wait p95", "histogram_quantile(0.95, sum by (le) (rate(surf_core_queue_wait_seconds_bucket{%s}[15m])))" % QSEL, unit="s", decimals=1), 6, 4)
queue.row("Queues")
queue.add(timeseries("Players waiting per queue", [("max by (queue) (surf_core_queue_length{%s})" % QSEL, "{{queue}}")], stack=True), 12, 8)
queue.add(timeseries("Wait until transfer", [
    ("histogram_quantile(0.5, sum by (le, queue) (rate(surf_core_queue_wait_seconds_bucket{%s}[%s])))" % (QSEL, RI), "{{queue}} p50"),
    ("histogram_quantile(0.95, sum by (le, queue) (rate(surf_core_queue_wait_seconds_bucket{%s}[%s])))" % (QSEL, RI), "{{queue}} p95"),
], unit="s"), 12, 8)
queue.add(timeseries("Transfers per minute by result", [
    ("sum by (queue, result) (rate(surf_core_queue_transfers_total{%s}[%s])) * 60" % (QSEL, RI), "{{queue}} {{result}}"),
], stack=True), 12, 8)
queue.add(timeseries("Failure ratio", [
    ('sum by (queue) (rate(surf_core_queue_transfers_total{%s, result="failure"}[%s])) / sum by (queue) (rate(surf_core_queue_transfers_total{%s}[%s]))' % (QSEL, RI, QSEL, RI), "{{queue}}"),
], unit="percentunit", max_=1, thresholds=steps((0.1, RED))), 12, 8)

# =====================================================================================================
# Microservice and RPC
# =====================================================================================================

rpc = Board("microservice-rpc.json", "surf-core-microservice-rpc", "surf-core · Microservice and RPC",
            "The microservice: RPC handling and calling, latency, failures, change bus, config and translation reloads.", [], tags=["microservice"])
rpc.row("Overview")
rpc.add(stat("Microservice", 'max(up{job="surf-core-microservice", @NET})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, graph=False, color_mode="background", no_value="DOWN"), 4, 4)
rpc.add(stat("Uptime", "max(process_uptime_seconds{@MS})", unit="s", graph=False), 4, 4)
rpc.add(stat("Calls / s", "sum(rate(surf_core_rpc_server_seconds_count{@MS}[5m]))", decimals=1), 4, 4)
rpc.add(stat("Failure ratio", 'sum(rate(surf_core_rpc_server_seconds_count{@MS, outcome="failure"}[5m])) / sum(rate(surf_core_rpc_server_seconds_count{@MS}[5m]))', unit="percentunit", thresholds=steps((0.01, YELLOW), (0.05, RED)), decimals=2, no_value="0"), 4, 4)
rpc.add(stat("p95 handling", "histogram_quantile(0.95, sum by (le) (rate(surf_core_rpc_server_seconds_bucket{@MS}[5m])))", unit="s", thresholds=steps((0.1, YELLOW), (0.5, RED)), decimals=3), 4, 4)
rpc.add(stat("p95 round trip", 'histogram_quantile(0.95, sum by (le) (rate(surf_core_rpc_client_seconds_bucket{@NET, platform!="microservice"}[5m])))', unit="s", thresholds=steps((0.1, YELLOW), (0.5, RED)), decimals=3), 4, 4)
rpc.row("Handling (microservice)")
rpc.add(timeseries("Calls per second by service", [("sum by (service) (rate(surf_core_rpc_server_seconds_count{@MS}[%s]))" % RI, "{{service}}")], stack=True), 12, 8)
rpc.add(timeseries("p95 handling time by service", [
    ("histogram_quantile(0.95, sum by (le, service) (rate(surf_core_rpc_server_seconds_bucket{@MS}[%s])))" % RI, "{{service}}"),
], unit="s"), 12, 8)
rpc.add(timeseries("Failures per second by method", [
    ('sum by (service, method) (rate(surf_core_rpc_server_seconds_count{@MS, outcome="failure"}[%s])) > 0' % RI, "{{service}}.{{method}}"),
], stack=True), 12, 8)
rpc.add(table("Slowest methods (p95, 1h)", [
    ("histogram_quantile(0.95, sum by (le, service, method) (rate(surf_core_rpc_server_seconds_bucket{@MS}[1h])))", ""),
    ("sum by (service, method) (increase(surf_core_rpc_server_seconds_count{@MS}[1h]))", ""),
    ('sum by (service, method) (increase(surf_core_rpc_server_seconds_count{@MS, outcome="failure"}[1h]))', ""),
], rename={"Value #A": "p95", "Value #B": "Calls (1h)", "Value #C": "Failures (1h)"}, units={"p95": "s"}, sort=("p95", True),
    overrides=[colored("p95", steps((0.1, YELLOW), (0.5, RED)), mode="color-text")]), 12, 8)
rpc.row("Calling (servers and proxies)")
rpc.add(timeseries("Calls per second by server", [('sum by (server) (rate(surf_core_rpc_client_seconds_count{@NET, platform!="microservice"}[%s]))' % RI, "{{server}}")], stack=True), 12, 8)
rpc.add(timeseries("p95 round trip by service", [
    ('histogram_quantile(0.95, sum by (le, service) (rate(surf_core_rpc_client_seconds_bucket{@NET, platform!="microservice"}[%s])))' % RI, "{{service}}"),
], unit="s"), 12, 8)
rpc.add(timeseries("Failure ratio by server and service", [
    ('sum by (server, service) (rate(surf_core_rpc_client_seconds_count{@NET, outcome="failure"}[%s])) / sum by (server, service) (rate(surf_core_rpc_client_seconds_count{@NET}[%s])) > 0' % (RI, RI), "{{server}} → {{service}}"),
], unit="percentunit", thresholds=steps((0.05, RED))), 12, 8)
rpc.add(timeseries("Change-bus events and reloads", [
    ("sum by (type) (rate(surf_core_change_events_total{@MS}[%s])) * 60" % RI, "change {{type}}"),
    ("sum by (feature) (increase(surf_core_config_reloads_total{@NET}[%s]))" % RI, "config reload {{feature}}"),
    ("sum(increase(surf_core_translation_reloads_total{@NET}[%s]))" % RI, "translation reloads"),
]), 12, 8)
rpc.row("Process")
rpc.add(timeseries("Heap", [('sum(jvm_memory_used_bytes{@MS, area="heap"})', "used"), ('sum(jvm_memory_max_bytes{@MS, area="heap"} > 0)', "max")], unit="bytes"), 8, 7)
rpc.add(timeseries("CPU", [("max(process_cpu_usage{@MS})", "process"), ("max(system_cpu_usage{@MS})", "system")], unit="percentunit", max_=1), 8, 7)
rpc.add(logs("Warnings and errors", '{@MS, level=~"WARN|ERROR|FATAL"}'), 8, 7)

# =====================================================================================================
# Data stores
# =====================================================================================================

data = Board("data.json", "surf-core-data", "surf-core · Data stores",
             "PostgreSQL (R2DBC pool, query and probe latency), Redis (connection and round trip of every process) and RabbitMQ.", [], tags=["data"])
data.row("Overview")
data.add(stat("Database", 'min(surf_core_probe_up{@MS, target="database"})', mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, color_mode="background", graph=False, no_value="-"), 4, 4)
data.add(stat("Database round trip", 'max(surf_core_probe_latency_seconds{@MS, target="database"})', unit="s", thresholds=steps((0.05, YELLOW), (0.25, RED)), decimals=3), 4, 4)
data.add(stat("Pool in use", 'max(surf_core_db_pool_connections{@MS, state="acquired"}) / max(surf_core_db_pool_max{@MS})', unit="percentunit", thresholds=PERCENT_STEPS, decimals=0), 4, 4)
data.add(stat("Redis disconnected", 'count(surf_core_redis_connected{@NET} == 0) or vector(0)', thresholds=steps((1, RED)), color_mode="background", graph=False, description="Processes whose Redis client is shut down."), 4, 4)
data.add(stat("Redis round trip (worst)", 'max(surf_core_probe_latency_seconds{@NET, target="redis"})', unit="s", thresholds=steps((0.01, YELLOW), (0.1, RED)), decimals=4), 4, 4)
data.add(stat("RabbitMQ", "min(surf_core_rabbitmq_connected{@MS})", mappings=UPDOWN_MAP, thresholds=UPDOWN_STEPS, color_mode="background", graph=False, no_value="-"), 4, 4)
data.row("Database")
data.add(timeseries("Connection pool", [
    ('max by (state) (surf_core_db_pool_connections{@MS})', "{{state}}"),
    ("max(surf_core_db_pool_max{@MS})", "max"),
], description="R2DBC pool of the microservice. pending: requests waiting for a connection."), 8, 8)
data.add(timeseries("Probe round trip", [('max(surf_core_probe_latency_seconds{@MS, target="database"})', "SELECT … LIMIT 1")], unit="s"), 8, 8)
data.add(timeseries("Count queries (every 5 minutes)", [
    ("max by (query) (rate(surf_core_db_query_seconds_sum{@MS}[15m]) / rate(surf_core_db_query_seconds_count{@MS}[15m]))", "{{query}}"),
], unit="s", description="Duration of the counts behind the player, clan and report numbers."), 8, 8)
data.add(timeseries("Probe and query failures", [
    ("sum by (target) (increase(surf_core_probe_failures_total{@NET}[%s]))" % RI, "probe {{target}}"),
    ("sum by (query) (increase(surf_core_db_query_failures_total{@MS}[%s]))" % RI, "query {{query}}"),
], bars=True, stack=True), 12, 8)
data.add(timeseries("RPC handling of database-heavy services (p95)", [
    ("histogram_quantile(0.95, sum by (le, service) (rate(surf_core_rpc_server_seconds_bucket{@MS}[%s])))" % RI, "{{service}}"),
], unit="s", description="Almost every RPC call reads or writes the database: slow handling usually means a slow database."), 12, 8)
data.row("Redis")
data.add(timeseries("Redis round trip per process", [('max by (server) (surf_core_probe_latency_seconds{@NET, target="redis"})', "{{server}}")], unit="s"), 12, 8)
data.add(state_timeline("Redis connected per process", [("min by (server) (surf_core_redis_connected{@NET})", "{{server}}")]), 12, 8)
data.row("RabbitMQ")
data.add(state_timeline("RabbitMQ (microservice)", [("min(surf_core_rabbitmq_connected{@MS})", "microservice")]), 12, 5)
data.add(timeseries("RPC throughput over RabbitMQ", [
    ("sum(rate(surf_core_rpc_server_seconds_count{@MS}[%s]))" % RI, "handled"),
    ('sum(rate(surf_core_rpc_client_seconds_count{@NET, platform!="microservice"}[%s]))' % RI, "sent"),
], unit="reqps"), 12, 5)
data.add(logs("Infrastructure logs (Alloy)", '{stack="surf-core-infra", container=~".*(postgres|redis|rabbit|valkey).*"}',
              description="Container output of Postgres, Redis and RabbitMQ shipped by Alloy."), 24, 9)

# =====================================================================================================
# Gameplay and social
# =====================================================================================================

game = Board("gameplay.json", "surf-core-gameplay", "surf-core · Gameplay and social",
             "Chat, friends, clans, transactions, vanish, reports and the essentials commands.", [], time="now-24h", tags=["gameplay"])
game.row("Totals")
game.add(stat("Chat messages (24h)", "sum(increase(surf_core_chat_messages_total{@NET}[24h]))", decimals=0, graph=False), 4, 4)
game.add(stat("Blocked (24h)", "sum(increase(surf_core_chat_messages_blocked_total{@NET}[24h])) or vector(0)", decimals=0, graph=False), 4, 4)
game.add(stat("Clans", "max(surf_core_clans_total{@MS})", graph=False), 4, 4)
game.add(stat("Friendships", "max(surf_core_friendships_total{@MS})", graph=False), 4, 4)
game.add(stat("Open reports", "max(surf_core_reports_open{@MS})", thresholds=steps((10, YELLOW), (50, RED)), graph=False), 4, 4)
game.add(stat("Vanished now", 'sum(surf_core_vanished_players{@NET, platform=~"paper|minestom"})', graph=False), 4, 4)
game.row("Chat")
game.add(timeseries("Chat messages per minute", [
    ("sum(rate(surf_core_chat_messages_total{@NET}[%s])) * 60" % RI, "sent"),
    ("sum(rate(surf_core_chat_messages_moderated_total{@NET}[%s])) * 60" % RI, "moderated"),
]), 12, 8)
game.add(timeseries("Blocked messages by reason", [("sum by (reason) (increase(surf_core_chat_messages_blocked_total{@NET}[%s]))" % RI, "{{reason}}")], stack=True, bars=True), 12, 8)
game.row("Social")
game.add(timeseries("Friend actions", [("sum by (action) (increase(surf_core_friend_actions_total{@MS}[%s]))" % RI, "{{action}}")], stack=True, bars=True), 8, 8)
game.add(timeseries("Clan actions", [("sum by (action) (increase(surf_core_clan_actions_total{@MS}[%s]))" % RI, "{{action}}")], stack=True, bars=True), 8, 8)
game.add(timeseries("Clans, friendships, open reports", [
    ("max(surf_core_clans_total{@MS})", "clans"),
    ("max(surf_core_friendships_total{@MS})", "friendships"),
    ("max(surf_core_reports_open{@MS})", "open reports"),
]), 8, 8)
game.row("Economy and moderation")
game.add(timeseries("Transaction actions", [("sum by (action) (increase(surf_core_transaction_actions_total{@MS}[%s]))" % RI, "{{action}}")], stack=True, bars=True), 8, 8)
game.add(timeseries("Vanished players per server", [('sum by (server) (surf_core_vanished_players{@NET, platform=~"paper|minestom"}) > 0', "{{server}}")], stack=True), 8, 8)
game.add(timeseries("Deaths per minute", [("sum by (server) (rate(surf_core_player_deaths_total{@NET}[%s])) * 60" % RI, "{{server}}")], stack=True), 8, 8)
game.row("Essentials")
game.add(bargauge("Top essentials commands (range)", [("topk(20, sum by (command) (increase(surf_core_essentials_commands_total{@NET}[$__range])))", "{{command}}")]), 10, 12)
game.add(timeseries("Essentials commands per minute", [("topk(10, sum by (command) (rate(surf_core_essentials_commands_total{@NET}[%s]))) * 60" % RI, "{{command}}")], stack=True), 14, 12)

# =====================================================================================================
# JVM and resources
# =====================================================================================================

jvm = Board("jvm.json", "surf-core-jvm", "surf-core · JVM and resources",
            "Every process (Paper, Folia, Minestom, Velocity, microservice): memory, GC, CPU, container limits, threads, disk.",
            [PLATFORM_VAR, ANY_SERVER_VAR], time="now-3h", tags=["jvm"])
jvm.row("Overview")
jvm.add(stat("Heap used (worst)", 'max(sum by (server) (jvm_memory_used_bytes{@SEL, area="heap"}) / sum by (server) (jvm_memory_max_bytes{@SEL, area="heap"} > 0))', unit="percentunit", thresholds=PERCENT_STEPS, decimals=0), 4, 4)
jvm.add(stat("GC time (worst)", "max(sum by (server) (rate(jvm_gc_pause_seconds_sum{@SEL}[5m])))", unit="percentunit", thresholds=steps((0.05, YELLOW), (0.1, RED)), decimals=2,
             description="Share of wall time spent in GC pauses."), 4, 4)
jvm.add(stat("CPU (worst)", "max(process_cpu_usage{@SEL})", unit="percentunit", thresholds=PERCENT_STEPS, decimals=0), 4, 4)
jvm.add(stat("Memory vs. limit (worst)", "max(surf_core_process_memory_rss_bytes{@SEL} / on (server) group_left surf_core_container_memory_limit_bytes{@SEL})", unit="percentunit", thresholds=PERCENT_STEPS, decimals=0, no_value="no limit"), 4, 4)
jvm.add(stat("Deadlocked threads", "sum(jvm_threads_deadlocked{@SEL}) or vector(0)", thresholds=steps((1, RED)), color_mode="background", graph=False), 4, 4)
jvm.add(stat("Uptime (shortest)", "min(process_uptime_seconds{@SEL})", unit="s", graph=False), 4, 4)
jvm.row("Memory")
jvm.add(timeseries("Heap used", [('sum by (server) (jvm_memory_used_bytes{@SEL, area="heap"})', "{{server}}")], unit="bytes"), 8, 8)
jvm.add(timeseries("Heap used / max", [('sum by (server) (jvm_memory_used_bytes{@SEL, area="heap"}) / sum by (server) (jvm_memory_max_bytes{@SEL, area="heap"} > 0)', "{{server}}")], unit="percentunit", max_=1, thresholds=PERCENT_STEPS), 8, 8)
jvm.add(timeseries("Non-heap (metaspace, code cache)", [('sum by (server, id) (jvm_memory_used_bytes{@SEL, area="nonheap"})', "{{server}} {{id}}")], unit="bytes"), 8, 8)
jvm.add(timeseries("Process memory and container limit", [
    ("max by (server) (surf_core_process_memory_rss_bytes{@SEL})", "{{server}} resident"),
    ("max by (server) (surf_core_container_memory_limit_bytes{@SEL})", "{{server}} limit"),
], unit="bytes", description="Resident set size (heap + native + direct buffers) against the cgroup limit: the OOM killer acts on this, not on the heap."), 12, 8)
jvm.add(timeseries("Allocation and promotion rate", [
    ("sum by (server) (rate(jvm_gc_memory_allocated_bytes_total{@SEL}[%s]))" % RI, "{{server}} allocated"),
    ("sum by (server) (rate(jvm_gc_memory_promoted_bytes_total{@SEL}[%s]))" % RI, "{{server}} promoted"),
], unit="Bps"), 12, 8)
jvm.row("GC")
jvm.add(timeseries("GC pause time per second", [("sum by (server, gc) (rate(jvm_gc_pause_seconds_sum{@SEL}[%s]))" % RI, "{{server}} {{gc}}")], unit="percentunit"), 8, 8)
jvm.add(timeseries("Longest GC pause", [("max by (server) (jvm_gc_pause_seconds_max{@SEL})", "{{server}}")], unit="s"), 8, 8)
jvm.add(timeseries("GC overhead and live data", [
    ("max by (server) (jvm_gc_overhead{@SEL})", "{{server}} overhead"),
    ("max by (server) (jvm_gc_live_data_size_bytes{@SEL} / jvm_gc_max_data_size_bytes{@SEL})", "{{server}} live / max old gen"),
], unit="percentunit", max_=1, description="JvmHeapPressureMetrics: GC time share over the last 5 minutes, and the old generation after the last full collection."), 8, 8)
jvm.row("CPU and threads")
jvm.add(timeseries("CPU", [("max by (server) (process_cpu_usage{@SEL})", "{{server}}")], unit="percentunit", max_=1), 8, 8)
jvm.add(timeseries("CPU vs. container limit", [
    ("max by (server) (process_cpu_usage{@SEL} * system_cpu_count{@SEL}) / max by (server) (surf_core_container_cpu_limit_cores{@SEL})", "{{server}}"),
], unit="percentunit", thresholds=PERCENT_STEPS, description="Cores in use divided by the cores the container may use."), 8, 8)
jvm.add(timeseries("CPU throttled (share of periods)", [
    ("sum by (server) (rate(surf_core_container_cpu_throttled_periods_total{@SEL}[%s]))" % RI, "{{server}} throttled periods/s"),
    ("sum by (server) (rate(surf_core_container_cpu_throttled_seconds_total{@SEL}[%s]))" % RI, "{{server}} throttled s/s"),
], description="The container hit its CPU limit; ticks get slow when this is not zero."), 8, 8)
jvm.add(timeseries("Threads", [
    ("max by (server) (jvm_threads_live_threads{@SEL})", "{{server}} live"),
    ("max by (server) (jvm_threads_peak_threads{@SEL})", "{{server}} peak"),
]), 8, 8)
jvm.add(timeseries("Thread states", [("sum by (state) (jvm_threads_states_threads{@SEL})", "{{state}}")], stack=True), 8, 8)
jvm.add(timeseries("System load per core", [("max by (server) (system_load_average_1m{@SEL} / system_cpu_count{@SEL})", "{{server}}")], thresholds=steps((1, RED))), 8, 8)
jvm.row("Runtime and disk")
jvm.add(timeseries("Disk free", [("min by (server) (disk_free_bytes{@SEL})", "{{server}}")], unit="bytes"), 8, 8)
jvm.add(timeseries("Open files", [("max by (server) (process_files_open_files{@SEL} / process_files_max_files{@SEL})", "{{server}}")], unit="percentunit"), 8, 8)
jvm.add(timeseries("Loaded classes and JIT time", [
    ("max by (server) (jvm_classes_loaded_classes{@SEL})", "{{server}} classes"),
    ("max by (server) (rate(jvm_compilation_time_ms_total{@SEL}[%s]))" % RI, "{{server}} JIT ms/s"),
]), 8, 8)
jvm.add(table("Java runtimes", [("max by (server, platform, version, vendor, runtime) (jvm_info{@SEL})", "")], hide=("Time", "Value")), 24, 7)

# =====================================================================================================
# Logs and errors
# =====================================================================================================

LOGSEL = '{network="$network", platform=~"$platform", server=~"$server"'
logs_board = Board("logs-errors.json", "surf-core-logs-errors", "surf-core · Logs and errors",
                   "Log volume, error lines, captured errors and the search by error code or player uuid.",
                   [PLATFORM_VAR, ANY_SERVER_VAR, textbox_var("error_code", "Error code", "The 8-character code a player got (or its beginning)."),
                    textbox_var("player", "Player uuid")], refresh="1m", tags=["logs"])
logs_board.row("Overview")
logs_board.add(stat("Errors captured (1h)", "sum(increase(surf_core_errors_captured_total{@SEL}[1h])) or vector(0)", thresholds=steps((10, YELLOW), (100, RED)), decimals=0), 6, 4)
logs_board.add(stat("Plugins with errors (1h)", "count(sum by (plugin) (increase(surf_core_errors_captured_total{@SEL}[1h])) > 0) or vector(0)", graph=False), 6, 4)
logs_board.add(stat("Lines shipped / s", "sum(rate(surf_core_log_lines_shipped_total{@SEL}[5m]))", decimals=1), 6, 4)
logs_board.add(stat("Lines dropped (1h)", "sum(increase(surf_core_log_lines_dropped_total{@SEL}[1h])) or vector(0)", thresholds=steps((1, ORANGE)), decimals=0, graph=False), 6, 4)
logs_board.row("Volume")
logs_board.add(loki_timeseries("Log lines per minute by level", [("sum by (level) (count_over_time(%s}[1m]))" % LOGSEL, "{{level}}")]), 12, 8)
logs_board.add(loki_timeseries("Warnings and errors per minute by server", [('sum by (server) (count_over_time(%s, level=~"WARN|ERROR|FATAL"}[1m]))' % LOGSEL, "{{server}}")]), 12, 8)
logs_board.row("Errors")
logs_board.add(timeseries("Errors captured by plugin", [("sum by (plugin) (increase(surf_core_errors_captured_total{@SEL}[%s]))" % RI, "{{plugin}}")], stack=True, bars=True), 8, 8)
logs_board.add(timeseries("Errors captured by hook", [("sum by (capture) (increase(surf_core_errors_captured_total{@SEL}[%s]))" % RI, "{{capture}}")], stack=True, bars=True), 8, 8)
logs_board.add(bargauge("Top plugins (range)", [("topk(10, sum by (plugin) (increase(surf_core_errors_captured_total{@SEL}[$__range])))", "{{plugin}}")], thresholds=steps((10, YELLOW), (100, RED))), 8, 8)
logs_board.add(logs("Error lines", '%s, level=~"ERROR|FATAL"}' % LOGSEL), 24, 10)
logs_board.add(logs("Search by error code and player uuid", '{network="$network"} | error_code=~`(?i)${error_code:regex}.*` | player=~`(?i)${player:regex}.*`',
                    description="Type an error code (or its beginning) or a player uuid into the variables above."), 24, 10)
logs_board.row("Log shipping")
logs_board.add(timeseries("Shipped, dropped, failed", [
    ("sum(rate(surf_core_log_lines_shipped_total{@SEL}[%s]))" % RI, "shipped/s"),
    ("sum by (server) (rate(surf_core_log_lines_dropped_total{@SEL}[%s])) > 0" % RI, "{{server}} dropped/s"),
    ("sum by (server) (rate(surf_core_log_push_failures_total{@SEL}[%s])) > 0" % RI, "{{server}} push failures/s"),
]), 12, 7)
logs_board.add(timeseries("Buffer per server", [("max by (server) (surf_core_log_buffer_lines{@SEL})", "{{server}}")]), 12, 7)

# =====================================================================================================
# Alerts and stack health
# =====================================================================================================

stack = Board("stack.json", "surf-core-stack", "surf-core · Alerts and stack health",
              "What is firing, and the health of the monitoring stack itself: Prometheus, Alertmanager, Loki, Grafana, Alloy.", [], tags=["alerts"])
STACK_JOBS = 'job=~"prometheus|alertmanager|loki|grafana|alloy"'
stack.row("Alerts")
stack.add(stat("Firing", 'count(ALERTS{alertstate="firing"}) or vector(0)', thresholds=steps((1, ORANGE)), color_mode="background", graph=False), 4, 4)
stack.add(stat("Critical", 'count(ALERTS{alertstate="firing", severity="critical"}) or vector(0)', thresholds=steps((1, RED)), color_mode="background", graph=False), 4, 4)
stack.add(stat("Pending", 'count(ALERTS{alertstate="pending"}) or vector(0)', thresholds=steps((1, YELLOW)), graph=False), 4, 4)
stack.add(stat("Stack targets down", "count(up{%s} == 0) or vector(0)" % STACK_JOBS, thresholds=steps((1, RED)), color_mode="background", graph=False), 4, 4)
stack.add(stat("surf-core targets", 'count(up{job="surf-core", @NET})', graph=False, description="Servers found by the service discovery."), 4, 4)
stack.add(stat("Notifications failed (1h)", "sum(increase(alertmanager_notifications_failed_total[1h])) or vector(0)", thresholds=steps((1, RED)), decimals=0, graph=False), 4, 4)
stack.add(table("Firing and pending alerts", [('max by (alertname, alertstate, severity, network, server) (ALERTS)', "")], hide=("Time", "Value"),
                rename={"alertname": "Alert", "alertstate": "State"},
                overrides=[colored("State", steps(), [{"type": "value", "options": {"firing": {"color": RED, "index": 0}, "pending": {"color": YELLOW, "index": 1}}}])]), 12, 9)
stack.add(timeseries("Alerts over time", [('count by (alertname) (ALERTS{alertstate="firing"})', "{{alertname}}")], stack=True, bars=True), 12, 9)
stack.row("Targets")
stack.add(state_timeline("Stack components up", [("max by (job) (up{%s})" % STACK_JOBS, "{{job}}")]), 12, 7)
stack.add(timeseries("Scrape duration by job", [("max by (job) (scrape_duration_seconds)", "{{job}}")], unit="s"), 12, 7)
stack.add(timeseries("Samples per scrape (surf-core)", [('sum by (server) (scrape_samples_scraped{job=~"surf-core.*", @NET})', "{{server}}")],
                     description="Series every process exports; a jump means a label with too many values."), 12, 8)
stack.add(timeseries("Service discovery and rule evaluation", [
    ("sum(rate(prometheus_sd_http_failures_total[%s]))" % RI, "HTTP SD failures/s"),
    ("sum by (rule_group) (rate(prometheus_rule_evaluation_failures_total[%s])) > 0" % RI, "rule failures {{rule_group}}"),
    ("sum(rate(prometheus_notifications_errors_total[%s]))" % RI, "notification errors/s"),
]), 12, 8)
stack.row("Prometheus")
stack.add(timeseries("Head series", [("max(prometheus_tsdb_head_series)", "series")]), 8, 7)
stack.add(timeseries("Samples appended per second", [("sum(rate(prometheus_tsdb_head_samples_appended_total[%s]))" % RI, "samples/s")]), 8, 7)
stack.add(timeseries("Storage", [("max(prometheus_tsdb_storage_blocks_bytes)", "blocks"), ("max(prometheus_tsdb_wal_storage_size_bytes)", "WAL")], unit="bytes"), 8, 7)
stack.row("Loki and Alertmanager")
stack.add(timeseries("Loki ingestion", [
    ("sum(rate(loki_distributor_lines_received_total[%s]))" % RI, "lines/s"),
    ("sum by (reason) (rate(loki_discarded_samples_total[%s])) > 0" % RI, "discarded {{reason}}"),
]), 8, 7)
stack.add(timeseries("Loki bytes received", [("sum(rate(loki_distributor_bytes_received_total[%s]))" % RI, "bytes/s")], unit="Bps"), 8, 7)
stack.add(timeseries("Alertmanager notifications", [
    ("sum by (integration) (rate(alertmanager_notifications_total[%s]))" % RI, "{{integration}} sent"),
    ("sum by (integration) (rate(alertmanager_notifications_failed_total[%s]))" % RI, "{{integration}} failed"),
]), 8, 7)
stack.add(timeseries("Memory of the stack", [("max by (job) (process_resident_memory_bytes{%s})" % STACK_JOBS, "{{job}}")], unit="bytes"), 12, 7)
stack.add(timeseries("CPU of the stack", [("sum by (job) (rate(process_cpu_seconds_total{%s}[%s]))" % (STACK_JOBS, RI), "{{job}}")], unit="percentunit"), 12, 7)

# =====================================================================================================
# Capacity and trends
# =====================================================================================================

cap = Board("capacity.json", "surf-core-capacity", "surf-core · Capacity and trends",
            "Weeks at a glance: daily peaks, growth of the player base, and how much headroom memory, CPU, slots and disks have.",
            [], time="now-30d", refresh="5m", tags=["capacity"])
cap.row("Overview")
cap.add(stat("Peak players (range)", "max(surf_core_network_players_online{@MS})", calc="max", graph=False), 4, 4)
cap.add(stat("Peak vs. 4 weeks before", "max_over_time(max(surf_core_network_players_online{@MS})[7d:5m]) / max_over_time(max(surf_core_network_players_online{@MS} offset 4w)[7d:5m])", unit="percentunit", decimals=0, graph=False,
             description="This week's peak relative to the peak of the week four weeks ago.", thresholds=steps(base=BLUE)), 4, 4)
cap.add(stat("Registered players", "max(surf_core_players_registered{@MS})", graph=False), 4, 4)
cap.add(stat("New players (7d)", "max(surf_core_players_registered{@MS}) - max(surf_core_players_registered{@MS} offset 7d)", graph=False,
             description="Growth of the registered players over the last 7 days."), 4, 4)
cap.add(stat("Highest memory vs. limit", "max(surf_core_process_memory_rss_bytes{@NET} / on (server) group_left surf_core_container_memory_limit_bytes{@NET})", unit="percentunit", thresholds=PERCENT_STEPS, decimals=0, graph=False, no_value="no limit"), 4, 4)
cap.add(stat("Disk full in (worst)", "min(disk_free_bytes{@NET} / clamp_min(-deriv(disk_free_bytes{@NET}[1d]), 1e-9))", unit="s", thresholds=steps((7 * 86400, YELLOW), (30 * 86400, GREEN), base=RED), graph=False, no_value="not filling",
             description="At the rate of the last day."), 4, 4)
cap.row("Players")
cap.add(timeseries("Daily peak and average players", [
    ("max_over_time(max(surf_core_network_players_online{@MS})[1d:5m])", "daily peak"),
    ("avg_over_time(max(surf_core_network_players_online{@MS})[1d:5m])", "daily average"),
], interval="1h"), 12, 8)
cap.add(timeseries("Unique and new players per day", [
    ("max_over_time(max(surf_core_unique_players_today{@MS})[1d:15m])", "unique per day"),
    ("max_over_time(max(surf_core_players_new_today{@MS})[1d:15m])", "new per day"),
], interval="1h"), 12, 8)
cap.add(timeseries("Registered players", [("max(surf_core_players_registered{@MS})", "registered")], interval="1h"), 8, 8)
cap.add(timeseries("Peak players by hour of day (this week vs. last week)", [
    ("max(surf_core_network_players_online{@MS})", "now"),
    ("max(surf_core_network_players_online{@MS} offset 1w)", "a week earlier"),
], interval="30m"), 16, 8)
cap.row("Headroom")
cap.add(timeseries("Heap headroom (daily minimum)", [
    ('min by (server) (min_over_time((sum by (server) (jvm_memory_max_bytes{@NET, area="heap"} > 0) - sum by (server) (jvm_memory_used_bytes{@NET, area="heap"}))[1d:5m]))', "{{server}}"),
], unit="bytes", interval="1h"), 12, 8)
cap.add(timeseries("Memory vs. container limit (daily maximum)", [
    ("max by (server) (max_over_time((surf_core_process_memory_rss_bytes{@NET} / on (server) group_left surf_core_container_memory_limit_bytes{@NET})[1d:5m]))", "{{server}}"),
], unit="percentunit", thresholds=PERCENT_STEPS, interval="1h"), 12, 8)
cap.add(timeseries("CPU vs. container limit (daily p95)", [
    ("max by (server) (quantile_over_time(0.95, (process_cpu_usage{@NET} * system_cpu_count{@NET} / on (server) group_left surf_core_container_cpu_limit_cores{@NET})[1d:5m]))", "{{server}}"),
], unit="percentunit", thresholds=PERCENT_STEPS, interval="1h"), 12, 8)
cap.add(timeseries("Proxy slots used (daily maximum)", [
    ('max by (server) (max_over_time((surf_core_players_online{@NET, platform="velocity"} / surf_core_players_max{@NET, platform="velocity"})[1d:5m]))', "{{server}}"),
], unit="percentunit", thresholds=PERCENT_STEPS, interval="1h"), 12, 8)
cap.add(timeseries("Lowest TPS per day", [
    ('min by (server) (min_over_time(surf_core_paper_tps{@NET, platform="paper", window="1m"}[1d]))', "{{server}}"),
], min_=0, max_=20, thresholds=TPS_STEPS, interval="1h"), 12, 8)
cap.add(timeseries("Disk free and 7-day forecast", [
    ("min by (server) (disk_free_bytes{@NET})", "{{server}} free"),
    ("min by (server) (predict_linear(disk_free_bytes{@NET}[3d], 7 * 86400))", "{{server}} in 7 days"),
], unit="bytes", interval="1h"), 12, 8)
cap.row("Growth of the data")
cap.add(timeseries("Loaded chunks (daily maximum)", [('max by (server) (max_over_time(sum by (server) (surf_core_world_chunks_loaded{@NET, platform="paper"})[1d:5m]))', "{{server}}")], interval="1h"), 8, 8)
cap.add(timeseries("Clans and friendships", [("max(surf_core_clans_total{@MS})", "clans"), ("max(surf_core_friendships_total{@MS})", "friendships")], interval="1h"), 8, 8)
cap.add(timeseries("Series in Prometheus", [("max(prometheus_tsdb_head_series)", "head series")], interval="1h"), 8, 8)


def main():
    for board in DASHBOARDS:
        path = os.path.join(OUT, board.file)
        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            json.dump(board.to_json(), handle, indent=2, ensure_ascii=False)
            handle.write("\n")
        print("wrote", os.path.relpath(path))


if __name__ == "__main__":
    main()
