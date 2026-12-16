import json
import sys

import akshare as ak

symbol, limit = sys.argv[1:]
rows = ak.fund_open_fund_info_em(symbol=symbol, indicator="单位净值走势")
rows = rows.dropna(subset=["净值日期", "单位净值"]).sort_values("净值日期").tail(int(limit))
print(json.dumps([
    {"date": str(date)[:10], "value": float(nav)}
    for date, nav in zip(rows["净值日期"], rows["单位净值"])
], allow_nan=False))
