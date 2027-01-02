// Minecraft clients that join like real players, driven over HTTP by driver.py:
// `POST /<player>/<action>` acts, `GET /<player>` reads what the player has seen
// so far.
import { readFileSync } from "node:fs";
import { createServer } from "node:http";
import { connect, type Socket } from "node:net";
import { text } from "node:stream/consumers";
import { deflateSync, inflateSync } from "node:zlib";
import { plain, Reader, Writer } from "./codec.ts";

type Phase = "login" | "configuration" | "play";
type Ids = Record<string, { protocol_id: number }>;

const [protocolDir, listenPort] = process.argv.slice(2) as [string, string];
const readProtocol = (file: string) =>
  JSON.parse(readFileSync(`${protocolDir}/${file}`, "utf8"));
const packets: Record<Phase, { clientbound: Ids; serverbound: Ids }> =
  readProtocol("packets.json");
const protocolVersion: number = readProtocol("version.json").protocol_version;

const clientboundNames = (phase: Phase) =>
  new Map(
    Object.entries(packets[phase].clientbound).map(([name, id]) => [
      id.protocol_id,
      name.replace("minecraft:", ""),
    ]),
  );
const names = {
  login: clientboundNames("login"),
  configuration: clientboundNames("configuration"),
  play: clientboundNames("play"),
};

type Input = {
  address: string;
  command: string;
  message: string;
  slot: number;
  x: number;
  y: number;
  z: number;
};

class Player {
  readonly #name: string;
  #socket: Socket | undefined;
  #phase: Phase = "login";
  #compression = -1;
  #sequence = 0;
  #settled: () => void = () => {};

  readonly seen = {
    connected: false,
    disconnectReason: null as string | null,
    messages: [] as string[],
    openedScreens: 0,
  };

  constructor(name: string) {
    this.#name = name;
  }

  async perform(action: string, input: Input) {
    switch (action) {
      case "join":
        return this.#join(input.address);
      case "leave":
        return this.#leave();
      case "chat":
        return this.#send("chat", (w) =>
          w
            .string(input.message)
            .long(BigInt(Date.now()))
            .long(0n) // salt
            .bool(false) // signature
            .varint(0)
            .bytes(Buffer.alloc(3)) // acknowledged messages
            .byte(0),
        );
      case "command":
        return this.#send("chat_command", (w) => w.string(input.command));
      case "hold":
        return this.#send("set_carried_item", (w) => w.short(input.slot));
      case "right-click":
        return this.#send("use_item_on", (w) =>
          w
            .varint(0) // main hand
            .position(input.x, input.y, input.z)
            .varint(1) // top face
            .float(0.5)
            .float(1)
            .float(0.5)
            .bool(false)
            .bool(false)
            .varint(++this.#sequence),
        );
      case "left-click":
        // Start breaking the block, then give up.
        for (const digging of [0, 2]) {
          this.#send("player_action", (w) =>
            w
              .varint(digging)
              .position(input.x, input.y, input.z)
              .byte(1)
              .varint(++this.#sequence),
          );
        }
        return;
      default:
        throw new Error(`Unknown action: ${action}`);
    }
  }

  /** Resolves once the player has either spawned or been turned away. */
  async #join(address: string) {
    if (this.seen.connected) throw new Error(`${this.#name} is already online`);
    this.#phase = "login";
    this.#compression = -1;
    this.seen.disconnectReason = null;

    const settled = new Promise<void>((resolve) => (this.#settled = resolve));
    const socket = connect(25565, address);
    this.#socket = socket;
    let buffered: Buffer = Buffer.alloc(0);
    socket.on("data", (chunk: Buffer) => {
      buffered = Buffer.concat([buffered, chunk]);
      for (;;) {
        const reader = new Reader(buffered);
        const length = reader.tryVarint();
        if (length === undefined || reader.remaining < length) return;
        const frame = reader.bytes(length);
        buffered = reader.rest();
        this.#receive(this.#decompress(frame));
      }
    });
    socket.on("error", (error) => (this.seen.disconnectReason ??= `${error}`));
    socket.on("close", () => {
      this.seen.connected = false;
      this.seen.disconnectReason ??= "Connection closed";
      this.#settled();
    });

    this.#write(
      new Writer()
        .varint(0)
        .varint(protocolVersion)
        .string(address)
        .short(25565)
        .varint(2), // login
    );
    this.#send("hello", (w) => w.string(this.#name).bytes(Buffer.alloc(16)));
    await settled;
  }

  async #leave() {
    const socket = this.#socket;
    if (!this.seen.connected || !socket) return;
    const closed = new Promise((resolve) => socket.once("close", resolve));
    socket.end();
    await closed;
  }

  #receive(reader: Reader) {
    const packet = names[this.#phase].get(reader.varint());
    switch (`${this.#phase}/${packet}`) {
      case "login/hello":
        throw new Error("The proxy must run in offline mode");
      case "login/login_compression":
        this.#compression = reader.varint();
        break;
      case "login/login_disconnect":
        this.#disconnected(plain(JSON.parse(reader.string())));
        break;
      case "login/custom_query": {
        // Like a vanilla client, don't understand any.
        const id = reader.varint();
        this.#send("custom_query_answer", (w) => w.varint(id).bool(false));
        break;
      }
      case "login/login_finished":
        this.#send("login_acknowledged");
        this.#phase = "configuration";
        this.#send("client_information", (w) =>
          w
            .string("ja_jp")
            .byte(2) // view distance
            .varint(0)
            .bool(true)
            .byte(0)
            .varint(1)
            .bool(false)
            .bool(true)
            .varint(0),
        );
        break;
      case "configuration/select_known_packs":
        this.#send("select_known_packs", (w) => w.varint(0));
        break;
      case "configuration/finish_configuration":
        this.#send("finish_configuration");
        this.#phase = "play";
        break;
      case "play/start_configuration":
        this.#send("configuration_acknowledged");
        this.#phase = "configuration";
        break;
      case "configuration/keep_alive":
      case "play/keep_alive":
        this.#send("keep_alive", (w) => w.bytes(reader.bytes(8)));
        break;
      case "configuration/disconnect":
      case "play/disconnect":
        this.#disconnected(plain(reader.nbt()));
        break;
      case "play/player_position": {
        const id = reader.varint();
        const position = reader.bytes(24);
        reader.bytes(24); // velocity
        const rotation = reader.bytes(8);
        this.#send("accept_teleportation", (w) =>
          w.varint(id).bytes(position).bytes(rotation),
        );
        this.#send("player_loaded");
        this.seen.connected = true;
        this.#settled();
        break;
      }
      case "play/system_chat": {
        const message = plain(reader.nbt());
        const actionBar = reader.bool();
        if (!actionBar) this.seen.messages.push(message);
        break;
      }
      case "play/open_screen": {
        const id = reader.varint();
        this.seen.openedScreens++;
        this.#send("container_close", (w) => w.varint(id));
        break;
      }
    }
  }

  #disconnected(reason: string) {
    this.seen.disconnectReason = reason;
    this.#socket?.end();
  }

  #send(name: string, write: (writer: Writer) => Writer = (w) => w) {
    const id = packets[this.#phase].serverbound[`minecraft:${name}`];
    if (!id)
      throw new Error(`${this.#name} can't send ${name} during ${this.#phase}`);
    this.#write(write(new Writer().varint(id.protocol_id)));
  }

  #write(packet: Writer) {
    let body = packet.build();
    if (this.#compression >= 0) {
      const compress = body.length >= this.#compression;
      body = new Writer()
        .varint(compress ? body.length : 0)
        .bytes(compress ? deflateSync(body) : body)
        .build();
    }
    this.#socket?.write(new Writer().varint(body.length).bytes(body).build());
  }

  #decompress(frame: Buffer): Reader {
    const reader = new Reader(frame);
    if (this.#compression < 0) return reader;
    const compressed = reader.varint() > 0;
    return compressed ? new Reader(inflateSync(reader.rest())) : reader;
  }
}

const players = new Map<string, Player>();

createServer(async (request, response) => {
  try {
    const [, name = "", action = ""] = (request.url ?? "").split("/");
    let player = players.get(name);
    if (!player) players.set(name, (player = new Player(name)));
    if (request.method === "POST") {
      await player.perform(action, JSON.parse((await text(request)) || "{}"));
    }
    response.end(JSON.stringify(player.seen));
  } catch (error) {
    response.writeHead(500).end(`${error}`);
  }
}).listen(Number(listenPort), "127.0.0.1");
