# YouTube (video upload + streaming; also Netflix/Hulu)

## Problem & scope
- Functional: upload video fast, watch smoothly, switch quality; mobile, web, smart TV; international users; most formats/resolutions; max video size 1 GB; 5M DAU, ~30 min/day average watch time.
- Non-functional: low infra cost, high availability/scalability/reliability, content protection (encryption). Use existing cloud (AWS/GCP/Azure) blob storage + CDN; building everything yourself is unrealistic.
- Two different workloads: ingest (few writes, heavy, can be slow) and playback (huge reads, must be smooth).

## Back-of-envelope
- Assumptions: 5M DAU, 5 videos watched/user/day, 10% of users upload 1 video/day, avg video 300 MB.
- New storage = 5M x 10% x 300 MB = 150 TB/day.
- CDN cost (CloudFront $0.02/GB, US streaming only) = 5M x 5 x 0.3 GB x $0.02 = $150,000/day. CDN is the dominant cost; deep dive must reduce it.
- Extension (assumptions): ~290 play/s (peak ~870); with 4 s HLS segments ~26,000 segment req/s (peak ~78,000); egress ~7.5 PB/day ~ 700 Gbps avg, ~50x ingress; transcoded ladder ~ 1x original size, so ~300 TB/day total.

## High-level design
- Client has two paths: watch -> CDN (nearest edge); everything else -> API servers (feed recommendation, generate upload URL, update metadata DB/cache, signup).
- Stores: Metadata DB (sharded + replicated) + Metadata cache; Original storage (blob); Transcoded storage (blob); Temporary storage (GOP + metadata during transcode; metadata in memory, video/audio in blob; freed after).
- Upload flow (a): client uploads to original storage via pre-signed URL -> transcoding servers -> (3a) transcoded storage -> CDN; (3b) completion queue -> completion handler -> update metadata DB + cache -> API tells client video is ready.
- Metadata flow (b): in parallel, client sends file name, size, format to API servers, which update cache and DB.
- Streaming: continuous delivery, protocols MPEG-DASH, Apple HLS, Microsoft Smooth Streaming, Adobe HDS; served from nearest edge.
- API: `POST /upload` -> pre-signed URL; `PUT <pre-signed URL>`; `GET video` streams from CDN.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Build vs buy | Own storage/CDN vs cloud | Cloud blob + CDN (Netflix uses AWS, Facebook uses Akamai). Cost: very high CDN bill |
| Upload path | Through API servers vs direct | Pre-signed URL (S3; Azure calls it Shared Access Signature): API servers carry no video bytes, only holders of URL can upload. Cost: one extra round trip |
| Upload speed | Single stream vs split by GOP | Parallel GOP upload, resume after failure; client splits, or server splits for old clients. Also use CDN as upload centers near users (NA, EU, Asia, SA) |
| Transcode orchestration | Fixed pipeline vs DAG | DAG (Facebook-style): creators need watermark, custom thumbnail, HD or not; stages run sequential/parallel. Cost: preprocessor + scheduler + resource manager |
| Module coupling | Sequential download -> encode -> upload | Message queues between modules: loose coupling, events run in parallel |
| CDN cost | All videos on CDN vs long-tail | Only popular videos on CDN; rest from high-capacity video servers; fewer encodes for unpopular, encode short videos on demand; skip regions where unpopular; at huge scale build own CDN with ISPs (Netflix: Comcast, AT&T, Verizon). Cost: slower start for rare videos / huge project |
| Content protection | - | DRM (FairPlay, Widevine, PlayReady), AES encryption + authorization policy, visual watermark |

## Deep dive
- Why transcode: raw HD 60 fps hour can be hundreds of GB; devices support limited formats; bandwidth varies so quality must adapt. Container (avi, mov, mp4) holds video/audio/metadata; codec (H.264, VP9, HEVC) compresses; bitrate = bits per unit time.
- DAG tasks: Inspection (quality, not corrupted), video encoding (360p, 480p, 720p, 1080p, 4k mp4), thumbnail (uploaded or generated), watermark, audio encoding, assemble.
- Pipeline: Preprocessor -> DAG scheduler -> Resource manager -> Task workers -> Encoded video.
  - Preprocessor: splits video into GOPs (few-second independently playable segments), generates DAG from config, caches GOP + metadata in temporary storage so encode retries work.
  - DAG scheduler: splits DAG into stages (stage 1: video, audio, metadata; stage 2: video encoding, thumbnail, audio encoding) and puts tasks into resource manager queue.
  - Resource manager: task queue (priority), worker queue (worker load, priority), running queue (task/worker pairs); scheduler picks highest-priority task + best worker, records pair in running queue, removes when done.
- Error handling: recoverable (a segment fails) -> retry several times then return error code; unrecoverable (corrupt format) -> stop that video's tasks, return error code.

| Failing component | Handling |
|---|---|
| Upload / transcoding | Retry |
| Split video | Send whole video, server splits |
| Preprocessor | Regenerate DAG |
| DAG scheduler | Reschedule task |
| Resource manager queue | Use replica |
| Task worker | Retry on new worker |
| API server | Stateless, route elsewhere |
| Metadata cache | Replicated; use another node, build new one |
| Metadata DB master / slave | Promote slave / use other slave and add replacement |

- Extension (not in book): multipart upload with resume (`GET upload` returns missing parts), `Idempotency-Key` on session creation, `transcode_tasks` table with lease for worker-death detection and idempotent task writes; completion counted per (video_id, stage, gop_index); origin shield + request collapsing for viral videos; purge CDN by prefix, not globally.

## Pitfalls & bottlenecks
- Pushing every video to CDN ($150,000/day for US alone).
- Sizing the transcode fleet for peak upload instead of letting the queue absorb it.
- Encoding the full ladder for videos nobody watches.
- Single rendition / no adaptive bitrate.
- Upload dropped midway with no resume; orphaned multipart parts cost money.
- Viral video hitting origin (thundering herd on miss); poison video crashing encoders (sandbox, quarantine).

## Interview talking points
- Compute 150 TB/day and $150,000/day; conclude CDN is the biggest cost.
- Separate streaming (CDN) from everything else (API servers).
- Upload flow with completion queue and pre-signed URL; parallel metadata update.
- Transcoding DAG: preprocessor, DAG scheduler, resource manager with 3 queues, task workers.
- Cost reduction based on long-tail view distribution; per-component failure table.
- Follow-ups: live streaming (lower latency protocol, less parallelism, different error handling), takedown of illegal/copyrighted content, view counting (stream + aggregate, eventual), segment length trade-off (VOD 4-6 s, low-latency live 1-2 s).
