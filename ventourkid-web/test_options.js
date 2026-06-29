import { Room } from 'livekit-client'; const r = new Room({ adaptiveStream: false }); console.log(r.options.adaptiveStream);
