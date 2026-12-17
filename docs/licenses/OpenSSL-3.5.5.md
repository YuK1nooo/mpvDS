# OpenSSL 3.5.5 embedded in libpython

## Scope and source

- Component: OpenSSL 3.5.5 (release date 2026-01-27), embedded in the prebuilt
  `libpython.so` files at `app/src/ytdlp/jniLibs/{arm64-v8a,armeabi-v7a,x86,x86_64}/libpython.so`.
- Origin: the OpenSSL 3.5.5 release tag of the OpenSSL project:
  <https://github.com/openssl/openssl/releases/tag/openssl-3.5.5>.
  The exact license text is copied verbatim from
  <https://raw.githubusercontent.com/openssl/openssl/openssl-3.5.5/LICENSE.txt>
  and stored as [`OpenSSL-3.5.5-LICENSE.txt`](OpenSSL-3.5.5-LICENSE.txt).
- The CPython 3.13.12 `libpython.so` binaries were cross-compiled with OpenSSL
  support by the mpvlibAndroid Python recipe referenced in
  [`mpvlibAndroid-1.1.11.1.md`](mpvlibAndroid-1.1.11.1.md). The prebuilt files
  were not rebuilt during this audit.

## Version evidence

Each of the four `libpython.so` files contains the ASCII string
`OpenSSL 3.5.5 27 Jan 2026`:

| ABI | File size (bytes) | libpython.so SHA-256 |
| --- | ---: | --- |
| arm64-v8a | 13,474,064 | `e41982d1d30ec6de8a2e71b4cb46d67849ee00e85a78685064a1573e2d610d90` |
| armeabi-v7a | 10,571,724 | `96baf206e847640175a76774103e765dd23b850a92f95ae3c114aef22bb9130f` |
| x86 | 11,400,648 | `87d45c647e5a457be6300bbebca2acb97a8f00a8eb5a365b6b3a97912ae3da5e` |
| x86_64 | 13,691,728 | `297ca623f33982d4fe4b1425e9981da51b73a15605f844c5db379480df978cd4` |

## License and copyright

OpenSSL is licensed under the Apache License 2.0. The upstream README at the
`openssl-3.5.5` tag states:

> Copyright (c) 1998-2026 The OpenSSL Project Authors
>
> Copyright (c) 1995-1998 Eric A. Young, Tim J. Hudson

The full Apache License 2.0 text is in `OpenSSL-3.5.5-LICENSE.txt`; this is the
same license family as the project's `Apache-2.0.txt`, retained separately here
to preserve the OpenSSL release's exact official text. OpenSSL's `LICENSE.txt`
at this tag is the complete license and no separate project-level NOTICE file is
part of that tag.
