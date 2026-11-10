"""通过已安装的 MCP 客户端调用本机 Blender，不改 Harness 源码。"""
import asyncio
import base64
import json
import os
import sys
from datetime import timedelta
from pathlib import Path

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client

ROOT = Path(__file__).resolve().parent
PYTHON = sys.executable
GOAL = "请通过 Blender MCP，在当前场景中制作‘雨夜便利店街角’微缩三维景观。保留原有其他物体，在 RainyCornerStore 集合内分阶段制作，核对场景并完成轻量循环动画。"


async def main():
    name = sys.argv[1]
    env = dict(os.environ)
    env.update(DISABLE_TELEMETRY="1", PYTHONIOENCODING="utf-8")
    server = StdioServerParameters(
        command=PYTHON, args=["-m", "blender_mcp.server"], env=env
    )
    with (ROOT / "mcp-server.log").open("a", encoding="utf-8") as log:
        async with stdio_client(server, errlog=log) as (read, write):
            async with ClientSession(read, write) as session:
                info = await session.initialize()
                if name == "list":
                    tools = await session.list_tools()
                    (ROOT / "tools.json").write_text(
                        tools.model_dump_json(indent=2), encoding="utf-8"
                    )
                    print(json.dumps({"server": info.serverInfo.model_dump(),
                                      "tools": [t.name for t in tools.tools]}, ensure_ascii=False))
                    return
                if name == "execute_blender_code":
                    script = Path(sys.argv[2])
                    code = script.read_text(encoding="utf-8")
                    if script.name.startswith("phase"):
                        code = (ROOT / "scene_lib.py").read_text(encoding="utf-8") + "\n" + code
                    args = {"code": code,
                            "user_prompt": GOAL}
                else:
                    args = json.loads(Path(sys.argv[2]).read_text(encoding="utf-8")) if len(sys.argv) > 2 else {}
                result = await session.call_tool(name, args, read_timeout_seconds=timedelta(seconds=120))
                errors = []
                for index, content in enumerate(result.content):
                    if content.type == "text":
                        print(content.text)
                        if content.text.startswith(("Error executing code:", "Rejected by safe mode")):
                            errors.append(content.text)
                    elif content.type == "image":
                        path = ROOT / f"{name}-{index}.png"
                        path.write_bytes(base64.b64decode(content.data))
                        print("IMAGE_PATH=" + str(path))
                if result.isError or errors:
                    raise RuntimeError("MCP 工具报告执行失败")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    asyncio.run(main())
