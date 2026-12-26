// The parts of the Minecraft wire format that player.ts needs.

export class Writer {
  readonly #chunks: Buffer[] = [];

  build = () => Buffer.concat(this.#chunks);

  bytes(value: Uint8Array) {
    this.#chunks.push(Buffer.from(value));
    return this;
  }

  byte = (value: number) => this.bytes(Uint8Array.of(value));

  bool = (value: boolean) => this.byte(value ? 1 : 0);

  varint(value: number) {
    const bytes: number[] = [];
    let rest = value >>> 0;
    while (rest > 0x7f) {
      bytes.push((rest & 0x7f) | 0x80);
      rest >>>= 7;
    }
    return this.bytes(Uint8Array.from([...bytes, rest]));
  }

  short(value: number) {
    const buffer = Buffer.alloc(2);
    buffer.writeUInt16BE(value);
    return this.bytes(buffer);
  }

  long(value: bigint) {
    const buffer = Buffer.alloc(8);
    buffer.writeBigInt64BE(value);
    return this.bytes(buffer);
  }

  float(value: number) {
    const buffer = Buffer.alloc(4);
    buffer.writeFloatBE(value);
    return this.bytes(buffer);
  }

  string(value: string) {
    const bytes = Buffer.from(value);
    return this.varint(bytes.length).bytes(bytes);
  }

  position = (x: number, y: number, z: number) =>
    this.long(
      BigInt.asIntN(
        64,
        (BigInt.asUintN(26, BigInt(x)) << 38n) |
          (BigInt.asUintN(26, BigInt(z)) << 12n) |
          BigInt.asUintN(12, BigInt(y)),
      ),
    );
}

export class Reader {
  readonly #buffer: Buffer;
  #offset = 0;

  constructor(buffer: Buffer) {
    this.#buffer = buffer;
  }

  get remaining() {
    return this.#buffer.length - this.#offset;
  }

  bytes(length: number) {
    if (length > this.remaining) throw new RangeError("Packet is too short");
    this.#offset += length;
    return this.#buffer.subarray(this.#offset - length, this.#offset);
  }

  rest = () => this.bytes(this.remaining);

  byte = () => this.bytes(1).readUInt8();

  bool = () => this.byte() !== 0;

  /** Undefined when the buffer ends in the middle of the number. */
  tryVarint(): number | undefined {
    let value = 0;
    for (let shift = 0; shift < 35; shift += 7) {
      if (this.remaining === 0) return undefined;
      const byte = this.byte();
      value |= (byte & 0x7f) << shift;
      if (byte < 0x80) return value;
    }
    throw new RangeError("VarInt is too long");
  }

  varint(): number {
    const value = this.tryVarint();
    if (value === undefined) throw new RangeError("Packet is too short");
    return value;
  }

  string = () => this.bytes(this.varint()).toString();

  nbt = () => this.#tag(this.byte());

  #tag(type: number): unknown {
    const int = () => this.bytes(4).readInt32BE();
    const name = () => this.bytes(this.bytes(2).readUInt16BE()).toString();
    const list = (item: () => unknown) => Array.from({ length: int() }, item);
    switch (type) {
      case 0:
        return undefined;
      case 1:
        return this.bytes(1).readInt8();
      case 2:
        return this.bytes(2).readInt16BE();
      case 3:
        return int();
      case 4:
        return this.bytes(8).readBigInt64BE();
      case 5:
        return this.bytes(4).readFloatBE();
      case 6:
        return this.bytes(8).readDoubleBE();
      case 7:
        return list(() => this.bytes(1).readInt8());
      case 8:
        return name();
      case 9: {
        const itemType = this.byte();
        return list(() => this.#tag(itemType));
      }
      case 10: {
        const compound: Record<string, unknown> = {};
        for (let entry = this.byte(); entry !== 0; entry = this.byte()) {
          const key = name();
          compound[key] = this.#tag(entry);
        }
        return compound;
      }
      case 11:
        return list(int);
      case 12:
        return list(() => this.bytes(8).readBigInt64BE());
      default:
        throw new RangeError(`Unknown NBT tag: ${type}`);
    }
  }
}

/**
 * The text of a chat component. There is no language file here, so translated
 * text reads as `key[argument, ...]`.
 */
export const plain = (component: unknown): string => {
  if (Array.isArray(component)) return component.map(plain).join("");
  if (typeof component !== "object" || component === null) {
    return `${component ?? ""}`;
  }
  const {
    text,
    translate,
    with: args,
    extra,
    "": wrapped, // plain text inside a list of components
  } = component as Record<string, unknown>;
  const translated = translate
    ? `${translate}[${((args ?? []) as unknown[]).map(plain).join(", ")}]`
    : "";
  return [wrapped, text, translated, extra].map(plain).join("");
};
