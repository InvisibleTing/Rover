<p align="center"><img src="rover_icon.png" width="140" alt="Rover"/></p>

<h1 align="center">ROVER</h1>
<p align="center">Explora y guarda video y audio de casi cualquier sitio de Internet.</p>

Rover es una app Android, gratuita y de código abierto, para descargar video y audio de YouTube, Bilibili, TikTok, Facebook, X/Twitter, Instagram, Reddit, Vimeo, Twitch, Dailymotion, SoundCloud y más de 1800 sitios (incluidos sitios para adultos) que soporta [yt-dlp](https://github.com/yt-dlp/yt-dlp).

## Qué hace

- **Pega un enlace o compártelo desde otra app** → Rover lee el video y lo descarga.
- **Videos cortos y largos**, listas de reproducción y canales.
- **Sin marca de agua** en TikTok, Douyin y Kuaishou/Kwai: Rover siempre elige el archivo original y oculta los formatos «watermarked». En Bilibili, YouTube, Facebook o X la marca que se ve es del reproductor, no del archivo, así que el video ya llega limpio.
- Elige calidad, formato (MP4, MKV, WebM), solo audio (MP3, M4A, Opus), subtítulos, recortes y capítulos.
- Descargas en segundo plano con aria2c, cola de descargas, historial y comandos personalizados de yt-dlp.
- Cookies (para contenido que pide iniciar sesión), proxy y actualización de yt-dlp desde la app.
- Interfaz propia alrededor de la grieta (tócala para descargar), cristal líquido en Android 13+, 15 paletas (Rover, Quetzal, Cósmico, Rubí, Bosque…), modo dinámico en Android 12+.
- Español primero; también incluye las traducciones de Seal.
- **Actualizaciones automáticas** desde los releases de este repositorio.

## Instalar

Descarga el APK de [Releases](https://github.com/InvisibleTing/Rover/releases/latest):
`arm64-v8a` para casi todos los teléfonos actuales; `universal` si no sabes cuál.

## Compilar

Ver [COMPILAR.md](COMPILAR.md).

## Créditos y licencia

Rover es un fork de [Seal](https://github.com/JunkFood02/Seal) de JunkFood02, que a su vez usa [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), FFmpeg y aria2c.
Se distribuye bajo **GPL-3.0**, igual que Seal (ver [LICENSE](LICENSE)).

Usa Rover solo para contenido que tengas derecho a descargar y respeta los términos de cada sitio.

Tipografía: [Instrument Sans](third_party/InstrumentSans-OFL.txt) (SIL OFL 1.1). El cristal líquido se inspira en [Backdrop](https://github.com/Kyant0/backdrop) de Kyant0.
