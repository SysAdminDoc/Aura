# External automation

Tasker, MacroDroid, Termux, adb and other apps can ask Aura to change the wallpaper, or to pause and
resume rotation. All of it is off until the person using the phone turns on
Settings > Wallpapers > External automation.

## Calls

Send a broadcast to the package `com.freevibe`, receiver `com.freevibe.service.TaskerActionReceiver`.

The two original actions take no extras and will keep working:

| Action | What it does |
| --- | --- |
| `com.freevibe.action.ROTATE_NOW` | Applies the next wallpaper from the current rotation settings |
| `com.freevibe.action.SHUFFLE_NOW` | The same |

Everything newer goes through `com.freevibe.action.AUTOMATION`, which needs two extras:

| Extra | Value |
| --- | --- |
| `com.freevibe.extra.API_VERSION` | `1` |
| `com.freevibe.extra.COMMAND` | One of the commands below |

| Command | Extras it takes | What it does |
| --- | --- | --- |
| `next` | `TARGET` | Applies the next wallpaper from the current rotation source |
| `collection` | `COLLECTION_ID`, `TARGET` | Applies a wallpaper from one of your collections |
| `pause` | none | Holds scheduled, unlock and screen-off rotations |
| `resume` | none | Lets them run again |

All extra names start with `com.freevibe.extra.`. `TARGET` is optional, and is `home`, `lock` or
`both`. Without it the wallpaper goes to the screens rotation is set to. Collection IDs are listed in
Settings > Diagnostics > External automation. They stay the same when the collection is renamed.

`com.freevibe.extra.CALLER_PACKAGE` is optional on every action. It's only a label for the log, since
Android doesn't tell a receiver who really sent a broadcast.

```sh
adb shell am broadcast -n com.freevibe/.service.TaskerActionReceiver \
  -a com.freevibe.action.AUTOMATION \
  --ei com.freevibe.extra.API_VERSION 1 \
  --es com.freevibe.extra.COMMAND collection \
  --el com.freevibe.extra.COLLECTION_ID 3 \
  --es com.freevibe.extra.TARGET lock
```

In Tasker, use Send Intent with the action, one `name:value` line per extra, the package
`com.freevibe` and Broadcast Receiver as the target. Numbers can be sent as text.

## Answers

An ordered broadcast gets a result code, with the reason as its data. `am broadcast` prints both.

| Code | Data | Meaning |
| --- | --- | --- |
| 1 | `accepted` | The change is queued, or rotation is paused or resumed |
| 2 | `disabled` | External automation is off |
| 3 | `rate_limited` | Too soon after the last one |
| 4 | `invalid_request` | An unknown command or extra, or a value that isn't allowed |
| 5 | `unsupported_version` | Written for a version this Aura doesn't know |

`accepted` doesn't mean the wallpaper has changed yet. The change runs through the same worker as
any other rotation, so it waits for a connection when it needs one, and
Settings > Diagnostics > Background work shows how it ended. An ID that doesn't exist changes
nothing and shows up there too, not in the answer.

## Limits

- One rotation every 30 seconds, whichever action asked for it. Pause and resume each have their own
  5 second limit, so a resume right after a pause gets through.
- A call with an extra Aura doesn't know, one the command doesn't use, or any data, type or clip on
  the intent is refused whole. There's no way to pass in a link, a file path, an API key, a community
  action or a video to extract.
- A pause ends when it's resumed by a call or in Settings, or when External automation is turned off.
  While paused, the Quick Settings tile, Next on the rotation notification and a `next` or
  `collection` call still work.
- Turning External automation off also drops a change that was asked for and hasn't run yet, such as
  one waiting for a connection.
- The last 20 calls, taken or not, are in Settings > Diagnostics > External automation. Refused ones
  fill at most half of that, so they can't push out the calls that worked. They stay on the phone.

## Versions

`API_VERSION` goes up only when a change would break an existing call. New commands and new optional
extras don't raise it.

The receiver is exported and has no permission of its own, because the automation apps it's for
couldn't hold one. What protects it is the switch being off by default, the fixed list of commands,
the strict extras and the rate limits. `MainActivity` can also be started with these actions and goes
through the same checks.
