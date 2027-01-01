// Words and signs that no text of Flyntro may have, for i18n/build.mjs (both apps) and landing/build.mjs (the pages of flyntro.com).
// Flyntro is not a dating app (CLAUDE.md rule 8): words that would make it look like one, per language (the build refuses them;
// the line "Made with ♥ in Kosovo" is the one allowed heart)
export const BAD = {
  en: /\bmatch|\bdat(e|es|ed|ing)\b|\bsingles?\b|\bcrush|\blove/i,
  sq: /dashuri|dashuro|beqar|flirt|match|romant|\btakim/i, de: /dating|\bdates?\b|liebe|verlieb|single|flirt|match|partnersuche|romant/i,
  fr: /rencontre|\bdates?\b|\bamour|amoureu|célibat|flirt|match|crush|romant/i, it: /appuntament|\bamore|innamor|single|flirt|match|crush|romant/i,
  tr: /flört|\başk|sevgili|bekar|eşleş|randevu|romant|match/i, ru: /знакомств|свидани|любов|влюб|романти|флирт|сердеч/i,
  sr: /упознавањ|љубав|забављ|спој|свидан|флерт|романти/i, 'sr-Latn': /upoznavanj|ljubav|zabavlj|spoj|svidan|flert|romanti/i,
  pl: /randk|miłoś|zakoch|flirt|singl|romant/i, ja: /出会い|デート|恋|婚活|マッチ|カップル|ときめき/, 'zh-Hans': /约会|配对|恋|缘分|交友|相亲|脱单|情侣|心动/,
  'zh-Hant': /約會|配對|戀|緣分|交友|相親|脫單|情侶|心動/, 'pt-BR': /namor|paquer|encontro|solteir|\bamor|flert|match|crush|casal|romant/i,
  'pt-PT': /namor|engat|encontro|solteir|\bamor|flirt|match|crush|casal|romant/i, es: /\bcitas?\b|\bligar|\bligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i,
  'es-MX': /\bcitas?\b|\bligar|\bligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i, id: /kencan|jodoh|pacar|cinta|naksir|gebet|match|romant/i,
  nl: /daten|\bdates?\b|liefde|verliefd|single|flirt|match|crush|relatie|romant/i, da: /\bdat(e|ing)|kærlighed|forelsk|single|flirt|match|kæreste|romant/i,
  nb: /\bdat(e|ing)|kjærlighet|forelsk|singel|flørt|match|kjæreste|romant/i, sv: /dejt|dating|kärlek|förälsk|singel|flört|match|pojkvän|flickvän|romant/i,
  fi: /treff|rakkau|ihastu|sinkku|flirt|match|deitti|seurustel|romant/i, el: /ραντεβού|έρωτ|ερωτικ|αγάπ|ταίρι|γνωριμί|φλερτ|match|ρομαντ/i,
};
// no arrows in texts people read (CLAUDE.md rule 7)
export const ARROWS = /[\u2190-\u21ff\u27a1\u2b05-\u2b07\u2b95]/;
