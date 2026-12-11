# Vettura 操作复刻 · Vettura Op Replay

`vettura_opreplay` 4.4.1 — MC 1.20.1 · Forge 47.x · 需要 Vettura 1.2.8+ · 客户端与服务端都要装

**中文** ｜ [English](#english)

> **这份文档和整个模组都是 AI 写的。** 代码、配置、说明文字均由 AI 生成，没有经过人工逐行审阅，
> 也没有在真实服务器上完整跑通全流程（录制 → 回放 → 自己复刻驾驶）。用之前请先备份存档，在测试世界里跑一遍再上正式档。
> 按现状提供，不附带任何担保；因使用本模组导致的存档损坏、车辆损失或服务器问题，请自行承担。

把一段真实驾驶**整车状态**录下来，之后让同一台车自己把这段路跑一遍——**驾驶位空着也能跑**，人坐在里面也行（握着方向盘）。

录的不是按键轨迹，是每一刻整台车的状态：位置、朝向、速度、角速度、转向、轮速与轮子转角、动力总成、油量、灯光。
回放就是把这一份份状态按刻盖回去，所以速度、转速、挡位、车身姿态都是录像里的值，不是重算出来的。

- MC 1.20.1 · Forge 47.x
- 依赖 Vettura 1.2.8+
- **客户端与服务端都要装**（自己坐进去跑时，物理在你的客户端算）
- 与 Vettura Remote Wheel 共存无冲突

---

## 安装

1. 把 `vettura-opreplay-4.4.1.jar` 丢进 `mods/`。
2. 服务端也要放同一个 jar；两边版本必须一致，否则连不上。
3. 首次启动会生成 `config/vettura_opreplay-common.toml`。

## 快速开始

1. 坐进车的 **0 号驾驶位**，按 **F8** 开始录制，正常开。
2. 再按 **F8** 结束 → 片段存到 `<存档>/vettura_opreplay/clip-*.json`。
3. 把车开回这段起点（**节点**）**12 格内**。
4. 按 **F9**，或用「复刻驾驶」右键这台车 → 界面打开，点 **▶**。
5. 车自己跑完，轻踩刹车熄火收尾。

---

## 复刻器：一个物品只认一台车

「复刻驾驶」（`vettura_opreplay:replay_drive`，指南针 + 纸 + 铁锭无序合成，创造页在「工具与实用物品」）。

- 第一次拿它右键某台车就**绑定**到那台车，之后只放那台车录的片段。
- 绑定写死在物品 NBT 上，多个复刻器互不影响。原来那台车没了会自动改绑到眼前这台。
- 开跑前三重核对：复刻器绑的车 = 眼前这台车、片段里的 `uid` = 眼前这台车、维度与轮数对得上。
- **同型号的另一台车也放不了**——认车实体，不认型号。

## 界面与键位

界面由 **F9** 或**右键车辆**打开，标题是车名（坐在车里会标注「你正坐在车里」），列表只有这台车的路线。

| 位置 | 作用 |
| --- | --- |
| 每行 `▶` / `↻` / `✕` | 放一次 / 循环 / 删除 |
| 底部 `自己开：开/关` | 允许自己坐进驾驶位跑（见下） |
| 底部 `接管` | 停掉这台车的回放 |
| 底部 `刷新` / `关闭` | 重新拉列表 / 关界面 |

| 键 | 作用 |
| --- | --- |
| F8 | 开始 / 结束录制（必须坐 0 号驾驶位） |
| F9 | 打开复刻界面 |
| F7 | 接管 / 中止回放 |

按键都能在「选项 → 控制 → 按键绑定 → Vettura 操作复刻」里改。

---

## 两种跑法

### 无人回放（默认）

驾驶位空着，服务端每刻把快照盖进物理。副驾、后排随便坐人；有人坐进驾驶位就中止。

### 自己复刻驾驶

想自己坐在车里被带着走：

1. 坐进 0 号驾驶位，准星对着**车上那个方向盘**右键，HUD 变成「松开方向盘」那种状态（`wheelHeld` 为真）。
2. 界面里把 `自己开：开`，或聊天框说一句 `我要自己复刻驾驶`。
3. 回界面点 ▶。

- 回放途中**松开方向盘立刻终止**。
- 跑完 / 接管 / 从驾驶位挪走都会自动退出这个模式。
- 原理：车里一坐人，物理归该客户端，服务端注入不执行。服务端按需把快照流给客户端（每包 100 帧），本地每跑完一步物理盖一帧。
- 该模式不循环；中途坐回副驾会自动退回服务端无人回放。

## 聊天口令

不进公共聊天，只回你一句确认。界面里也有同样的按钮。

| 输入 | 作用 |
| --- | --- |
| `我要接管` | 结束当前这段复刻，车交回你手上 |
| `我要自己复刻驾驶` | 开关「自己复刻驾驶」，前提是握着车上的方向盘 |

内部还有 `/opreplay take`、`/opreplay self` 两个子命令，行为一致。

---

## 一帧是什么

`111 + 12 × 轮数` 字节，4 轮车 = **159 字节/帧**，20 帧/秒：

| 类别 | 字段 |
| --- | --- |
| 位姿 | x / y / z、四元数 qx qy qz qw |
| 运动 | 线速度 vx vy vz、角速度 wx wy wz |
| 转向与轮 | steer、每轮 travel / spinRate / spin |
| 动力总成 | omega、gear、clutch、pedal、shiftTarget/Left/Total、fourWheel、low、ignition(+time)、coolant、fuelFlow、manualHold、autoShift、power、engineOn、mode、motorKw |
| 车体 | fuel、lamps |

约 3.2 KB/秒（190 KB/分钟），JSON 里 base64 后约 255 KB/分钟；默认上限 20 分钟一段。

## 回放为什么准

mixin 注入在 `VehiclePhysics.tick` 的 **RETURN**：一步物理算完的瞬间 `apply(快照)`。
它之后 `drive()` 才 `place()` 并给周围玩家发 `Sync`——所以别人看到的位置、朝向、速度就是录像那份，不存在「重算一遍慢慢跑偏」。

第一帧连油量和灯光一起还原，之后让油自己烧、灯自己算。

---

## 配置

`config/vettura_opreplay-common.toml`

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `max_ticks` | 24000 | 单段最长刻数（20 分钟） |
| `node_radius` | 12 | 开跑前车必须进到节点这个距离内，0 = 不限制 |
| `auto_align` | true | 开始时把车精确摆回节点位姿 |
| `tail_ticks` | 30 | 结束后轻踩刹车收尾的刻数 |
| `pick_radius` | 24 | 找车的半径 |
| `show_hud` | true | 录制/回放 HUD |

## 已知限制

- 片段与车实体一对一绑定：换车、拆车、同型号的另一台都不认，得重录。
- 自己复刻驾驶里方向盘与油门会被快照覆盖——你是被带着走，不是你在开。
- 该模式依赖客户端参与，6 秒没有进度会自动收尾。
- 旧格式（4.0.0 之前）的片段没有车辆 `uid`，会被拒绝，重录即可。

## 从源码构建

```bash
# JDK 17；libs/ 下要放 vettura-1.2.8.jar
./gradlew build        # 或 gradle build
# 产物：build/libs/vettura-opreplay-<version>.jar
```

`mixin` 配置在 `vettura_opreplay.mixins.json`，jar manifest 里的 `MixinConfigs` 必须指向它，否则混入不会加载。

## 版本

| 版本 | 变化 |
| --- | --- |
| 4.4.1 | 修 `OpenGui` 未注册导致界面打不开；F9 恢复为开界面 |
| 4.4.0 | 撤掉车内聊天提示；界面自动识别你坐的车，只列它的路线 |
| 4.3.0 | 界面改为右键车辆 / F9 打开；界面加「接管」 |
| 4.2.0 | 自己复刻驾驶途中松手即终止；模式开关进界面 |
| 4.1.1 | 「握住方向盘」改成认车上的方向盘（`wheelHeld`） |
| 4.1.0 | 复刻器绑定单车；聊天口令；自己坐进去时回放跑在本地客户端 |
| 4.0.0 | 重写为单一「整车状态快照」模型 |
| 3.0.0 及更早 | 旧模型，不再兼容 |

---

<a id="english"></a>

# English

> **This document and the whole mod were written by AI.** The code, config and prose are AI-generated, not
> reviewed line by line by a human, and the full flow (record → replay → self-drive) has not been verified
> end to end on a real server. Back up your world and try it in a test instance first.
> Provided as-is, without warranty of any kind; use at your own risk.

Record a real drive as **whole-vehicle state**, then let the same truck drive that route again by itself —
**with the driver's seat empty**, or with you sitting in it while gripping the wheel.

It does not record your key presses. It records what the vehicle *was* at every tick: position, orientation,
velocity, angular velocity, steering, wheel travel / spin rate / spin angle, drivetrain, fuel, lamps.
Playback stamps those states back frame by frame, so speed, rpm, gear and body attitude are the recorded
values — not re-simulated.

- Minecraft 1.20.1 · Forge 47.x
- Requires Vettura 1.2.8+
- **Install on both client and server** (when you ride along, physics runs on your client)
- Coexists with Vettura Remote Wheel

---

## Install

1. Drop `vettura-opreplay-4.4.1.jar` into `mods/`.
2. Put the same jar on the server; both sides must run the same version or they cannot connect.
3. `config/vettura_opreplay-common.toml` is created on first launch.

## Quick start

1. Sit in **seat 0** of a truck, press **F8**, drive normally.
2. Press **F8** again to stop → the clip is saved to `<world>/vettura_opreplay/clip-*.json`.
3. Drive the truck back within **12 blocks** of that clip's start ("node").
4. Press **F9**, or right-click the truck with the *Replay Drive* item → the screen opens, hit **▶**.
5. The truck finishes the run by itself and coasts to a stop.

---

## The item: one recorder, one truck

*Replay Drive* (`vettura_opreplay:replay_drive`; compass + paper + iron ingot, shapeless; creative tab
"Tools & Utilities").

- The first right-click on a truck **binds** the item to that truck; afterwards it only plays clips recorded by it.
- Binding lives in the item's NBT, so several recorders never interfere. If the bound truck is gone, the item rebinds to the one in front of you.
- Three checks before playback: item's bound truck = target truck, clip's `uid` = target truck, dimension and wheel count match.
- **A different truck of the same model is rejected** — it is bound to the entity, not the model.

## Screen and keys

Open with **F9** or by **right-clicking the truck**. The title shows the truck's name (plus "you are sitting
in it" when you are), and the list only contains that truck's routes.

| Where | Action |
| --- | --- |
| Per row `▶` / `↻` / `✕` | play once / loop / delete |
| `自己开：开/关` (self-drive) | allow you to sit in the driver's seat (see below) |
| `接管` (take over) | stop this truck's playback |
| `刷新` / `关闭` | refresh / close |

| Key | Action |
| --- | --- |
| F8 | start / stop recording (seat 0 required) |
| F9 | open the replay screen |
| F7 | take over / abort playback |

All keys are rebindable under *Options → Controls → Key Binds → Vettura Op Replay*.

---

## Two ways to run

### Empty-cabin replay (default)

The driver's seat stays empty and the server stamps the snapshot into the physics every tick. Passengers
anywhere else are fine; someone entering seat 0 aborts it.

### Self-drive (you ride along)

1. Sit in seat 0, aim at **the truck's own steering wheel** and right-click it until the HUD reads "release wheel"
   (the entity's `wheelHeld` flag is set).
2. Turn on `自己开` in the screen, or type `我要自己复刻驾驶` in chat.
3. Hit ▶ in the screen.

- **Releasing the wheel mid-playback terminates it immediately.**
- The mode ends automatically when the run finishes, you take over, or you leave the seat.
- Why: with a player seated, physics belongs to that client and server-side injection never runs. The server
  streams snapshots to the client on demand (100 frames per packet) and the client stamps one per physics step,
  so the truck still follows the recording while you sit inside.
- No looping in this mode; if you move to a passenger seat, the server-side replay resumes.

## Chat commands

They never reach public chat — you only get a local confirmation. The screen has the same buttons.

| Type | Effect |
| --- | --- |
| `我要接管` | end the current playback, hand the truck back to you |
| `我要自己复刻驾驶` | toggle self-drive (requires gripping the truck's wheel) |

Equivalent subcommands: `/opreplay take`, `/opreplay self`.

---

## What a frame holds

`111 + 12 × wheels` bytes — **159 bytes/frame** for a 4-wheel truck, 20 frames per second:

| Group | Fields |
| --- | --- |
| Pose | x / y / z, quaternion qx qy qz qw |
| Motion | velocity vx vy vz, angular velocity wx wy wz |
| Steering & wheels | steer, per-wheel travel / spinRate / spin |
| Drivetrain | omega, gear, clutch, pedal, shiftTarget/Left/Total, fourWheel, low, ignition (+time), coolant, fuelFlow, manualHold, autoShift, power, engineOn, mode, motorKw |
| Body | fuel, lamps |

≈3.2 KB/s (190 KB/min); ≈255 KB/min once base64-encoded inside JSON. Default cap: 20 minutes per clip.

## Why playback stays true

The mixin injects at **RETURN** of `VehiclePhysics.tick`: the moment a physics step finishes, the snapshot is
applied. Only afterwards does `drive()` call `place()` and send `Sync` to nearby players — so what everyone sees
is the recorded pose and velocity, never a re-simulation drifting away.

The first frame also restores fuel and lamps; afterwards fuel burns and lamps behave normally.

---

## Config

`config/vettura_opreplay-common.toml`

| Key | Default | Meaning |
| --- | --- | --- |
| `max_ticks` | 24000 | max ticks per clip (20 min) |
| `node_radius` | 12 | truck must be within this distance of the node before playing, 0 = off |
| `auto_align` | true | snap the truck exactly onto the node at start |
| `tail_ticks` | 30 | ticks of light braking after the clip ends |
| `pick_radius` | 24 | search radius for the target truck |
| `show_hud` | true | recording / playback HUD |

## Known limits

- A clip is bound to one vehicle entity: different truck, wrecked truck, or another of the same model — all rejected, re-record.
- In self-drive, steering and throttle are overwritten by the snapshots: you are being carried, not driving.
- Self-drive needs the client mod; if no progress arrives for 6 seconds the session closes itself.
- Clips from before 4.0.0 carry no vehicle `uid` and are refused — record a new one.

## Build from source

```bash
# JDK 17; put vettura-1.2.8.jar into libs/
./gradlew build        # or: gradle build
# output: build/libs/vettura-opreplay-<version>.jar
```

Mixin config is `vettura_opreplay.mixins.json`; the jar manifest's `MixinConfigs` must point at it or the mixins
silently never load.

## Version history

| Version | Change |
| --- | --- |
| 4.4.1 | Fixed the screen not opening (`OpenGui` packet was never registered); F9 opens the screen again |
| 4.4.0 | Removed the in-car chat prompt; the screen detects the truck you sit in and lists only its routes |
| 4.3.0 | Screen opens by right-clicking a truck or F9; added "take over" button |
| 4.2.0 | Self-drive ends the moment you release the wheel; mode toggle moved into the screen |
| 4.1.1 | "Gripping the wheel" now means the truck's own wheel (`wheelHeld`), not a hand-held item |
| 4.1.0 | One recorder per truck; chat commands; local-client playback when you sit inside |
| 4.0.0 | Rewrite around a single whole-vehicle snapshot model |
| 3.0.0 and older | Old model, no longer compatible |

> （注：部分内容由豆包 AI 生成）