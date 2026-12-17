import { hasInsiderAccess } from './ranks.mjs';
export class HologramError extends Error { constructor(message){super(message);this.status=422;} }
export const canHologram=hasInsiderAccess;
export function cleanHologram(input){
  if(input===null||input===undefined||input==='')return null;
  if(typeof input!=='string'||input.length>1024)throw new HologramError('Maximum 1024 characters including formatting');
  const text=input.normalize('NFC').trim();let normalized='',visible='',gradient=false;
  for(let i=0;i<text.length;){
    if(text.slice(i,i+9).toLowerCase()==='<gradient'){
      const end=text.indexOf('>',i);if(end<0)throw new HologramError('Unclosed gradient tag');
      const tag=text.slice(i,end+1).toLowerCase();
      if(gradient||!/^<gradient:(#[0-9a-f]{6}:){1,7}#[0-9a-f]{6}>$/.test(tag))throw new HologramError('Use 2 to 8 #RRGGBB gradient colors; no nesting');
      normalized+=tag;gradient=true;i=end+1;continue;
    }
    if(text.slice(i,i+10).toLowerCase()==='</gradient'){
      if(!gradient||text.slice(i,i+11).toLowerCase()!=='</gradient>')throw new HologramError('Unmatched gradient closing tag');
      normalized+='</gradient>';gradient=false;i+=11;continue;
    }
    const cp=text.codePointAt(i),ch=String.fromCodePoint(cp);i+=ch.length;
    if((ch==='&'||ch==='Â§')&&i<text.length){
      const code=text[i].toLowerCase();
      if(code==='#'){
        const hex=text.slice(i+1,i+7);if(!/^[0-9a-fA-F]{6}$/.test(hex))throw new HologramError('Use &#RRGGBB for HEX colors');
        normalized+='&#'+hex.toLowerCase();i+=7;continue;
      }
      if('0123456789abcdefrlomn'.includes(code)){normalized+='&'+code;i++;continue;}
      if(ch==='Â§'||code==='k')throw new HologramError('Unsupported formatting code');
    }
    if(/[\p{Cc}\p{Cf}\p{Cs}\p{Co}\p{Zl}\p{Zp}]/u.test(ch))throw new HologramError('Invalid hologram character');
    normalized+=ch;visible+=ch;
  }
  if(gradient)throw new HologramError('Unclosed gradient tag');
  if(!visible.trim())return null;
  if([...visible].length>32)throw new HologramError('Maximum 32 visible characters');
  return normalized;
}
