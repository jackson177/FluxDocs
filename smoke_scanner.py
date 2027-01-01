"""Android scanner test using deterministic, synthetic English/Arabic fixture images."""
import base64
import json
import pathlib
import re
import subprocess
import tempfile
import time
import unicodedata

MIXED_PNG = (
    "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"
)

COLOR_PNG = (
    "iVBORw0KGgoAAAANSUhEUgAAA+gAAAV4BAMAAADBO+quAAAAMFBMVEX////39/fg4ODBwcGbm5t1dXVnZ2dXV1dHR0c6OjogICDmFB4UFBQMDA"
    "wDAwMAAABwc4TzAAAXTklEQVR42u3cbZAcd33g8d/M7krYdZeMJDu6uJJjLQscUcfdIj9UUB1IWMIEA+cFHAgixnJi7ip1BBaOe8hDWcZgUpWr"
    "RMvji5BDAuwQcya7d6lUUYlNlLsCApTR1j2UODDWFqkiMbGyW4ktWfsw/3sxPTM93T2zs9pV5c76fN5ot3d6ejTf7n93z0NHAAAAAAAAAAAAAA"
    "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA8PepdnGz1Q8dOvjCx5547Mu9Uw+++uD4o998dG7N+XffeMfelcce"
    "eeyS/b923/DqW370iUe//Pji0LPsOHTw0NPf/OKXrRTVXjSTWr4ykZt61W+3Ji69qTvtBSmdK69pP7PQuuVD4z23TCmldPbhe8YrF3qs9ffVhx"
    "/Ym588k9L50jp5OLuzdPpVhdkzF4qzjLwte0wflLfST3efvKXOkxqj7TUhNX9hcPTbOrP/YLwUvfdOy9FTSs1/k4uVUlptFJrf272v5geHit5Z"
    "jVP6mMAVfmwh9+wtHWg/08e7E1cPDIq+Jzf7/6qKnlYODIye0v2dqVtTSqn35rV39PT92DDRc39qHpC4vD+f6Xn6/i6b/Ir8xHON/tFHzuRveX"
    "dV9PTsGtFXO7uVn0wppemeG74k9RpfX/SKoYlXpJTS6YPX1q67daYbfTSllJ47eO223e9KKaUP9I9+e0opfWjvtu23nkopPdeoip4mB0dPf9Fz"
    "b39bWqmaD+zdVrvu1uPrif6Jvduue2154CB7Th9sparf2Yn+Lzp76Nrrcy3L0UcXOjv9q05VrB7bbzqVGz96ox+JiNrue1NKK+2DgeOlgeEVua"
    "OC+m356Ef6/686h5/7UkrfV7ngpfk9ce0dWZ6RhZSWsjG3djR1nuBy9FemlD6X/bwzN5h2b3n1QkpLfaNH1I+mlKayqiktLaSV3JFc/UxKq90j"
    "wX1DRm+vJrXjKT2ncuF0ayalpe4xd/14K/o1KaWPtieOpZSe6RO9NpPShc78d3UH09wtX1k5xHarjXW3xrGUnjmWUu7M8ZqU0mdzs71hqOjd1e"
    "QlnbGBfND8c3p1K/p7elaFu1J74ytF39Iz/1hK6c9K0ce6W3Jl9DjWGdGvTOn7t/fcuveRRNSPDRP9fT3ngJM69/inKa32bAgH28/U93tfaDlS"
    "HX1/Ss3xnpLnStFrp1I6OSj6/s6R2P6U7vvJ/LJHUkr/o3c1HSZ676s908/z86/1zvDGiPPz+QmPRUSMRcS7u9OWFiPur55/snf+4xEvKA2maT"
    "Zi76AH8Y2ILa25DkScfCpiezdx7yOJiOX59f0PZyMmRO+5/X0Rv1uefH3Ecm7bbE5F7KiefyrikdzvpyNq5ad4bo03BVYiohERUZuK5txqK3Xn"
    "kSyd3NBTsih68YSttSkUHWht3R1fjtjaqJp/tLV1d/PNR7y38oBx0KNInYfTiKXF1dnYMpF/JLHR6DXR87b2btJtRyK+l//9qYiRykPgLRHNuX"
    "y+6aqRfHGNR5HaW/pYxErvgHwk4osbe0oaz/vjsvVGvyFiuWL7n4g41nMGFH3GyBsiLiwWRvKRi3/eb454PGIu4u7cI5ndcPRToueNRzSr72Wu"
    "J/psxIE+86/2TPhma8jvP4L3G/sXs7ubjvhOxA25RzK/sadkovB/EX0i4snqPf188VDsTX3m711pVjvnVL23WjN6dhwX8xHL3RVnpLD7uIhn5E"
    "jESdELR2x/Wnl4tty7H57vczR0IGKmZ0KzYjSvHYn4g0GPYjTb0kcmYnkuornYPoOL0dah/QaMNDY8VjzPoteqx74dxUG7X/Ty/FXRR8fX2DHf"
    "HLE0n61sEdE8EbXxfo9kvX4qYsnwXrkzLR37NIc676mV9gOpIvrLI9LA530y255fnCU+GXFk0DFH+5Wg7lur031v9AsbPue7fKKnUvT6UPOnVq"
    "m8q/9LxHODRtixqSz2tRGfjoj4VsSbN+kJGZ2K+E+iDxe9YKH/ll44Sl8szL79pj9uRHxq0GP+1Yi4Nzspn22/LNBv9VunfRHN6ed59NHNuqM0"
    "9BlXYaVZ7Ca/ojPX0rH+6911h++LaM5GxMhkdqi+GrG1sbgpG8F7i+8t2NKHtjr0a5lzFQNF+rn5vjvl5nc/EBE/mG+dn7Ve/F2djXr5taD92f"
    "77mXU87p2TEb8eol/cic/Qw+xEeYexfMfMGjM174yI2Nk5P+v3WlCvu2sdU31u8u8ilk+Ivo69/cCdd78DgEbFGrPm+vKJkxEReyO+1Rku3rcZ"
    "/4stUxG/vyj6midYlcd226q39PK0WqM8e/3h8cGP4v3vbr/Sk71j9532kdzixt4ie1vE6r0h+jDRy5t2o//5cqPvmfv5Wq1Wf9G9EWP3DxjZ//"
    "OHb/yt1mM/0nmlZzn/lvrFGzsRcXpe9KGiz5fuqM+pU7N0Vl48CUxPPHBfxFsbfXfKI2/5tWxMH2nEcha9uRhjE8VH8me1Wq32D9fz37utfbQg"
    "ej7JXOVbpmdL74+O9xneS/PXS3uH5m9EbJkcZrvsvs3bPJEdyZ2teqd26PPX2YgfzIledDKi4tuFKxGjjWGil+cvR4+l6YhhvkV4U8SV7ZdVp7"
    "K31Fc28tLDbRHpDSF6xVn1ruqz8vHiidgf9Jl/e/HcrvTJxU9HbB3isRRO0q7LHknFGfuQG/pnLo8Nfd3R5ytnaUZh1B6Z7POm9Hxx+L2p4r3Q"
    "0xFja592146URvuqg4bh7WtE/HyIXvJ45WFyc67w8caR6PPxk+8VPzE5UfFe6Mps9/NPA17/KcTdMh4Rq3MRkxf3VIx8JuLZk6KXXYjsMLn3+O"
    "xENrq27YxYrTz1+WFh+K1NdV5gyZke5l2z0so3ERFx4qLfcNs3fpls6OuOvhqdt64Lu+ot+Q34luLnH/Pz5zfi0fHCRyojovVlhsZaD+XFEc90"
    "X1edzLbwuYgtF7ehfzbi3KzoVSfa90XcU5789d69cH064mz1SjMdcUfu9z2Vn5dYrhxPyht27sPOp7It/OsRWw5czDOxZzzi7SF6lZmIK3p2pg"
    "ezSvHR3O61kb3hXTbbO//dlZ+XGGqnPtnzmaqnsnO1wiMZ/on4XMT5y2NDX7/it1bHut9a7Q7Ia3xr9TM991b+1mrE7RVviBa+gTjS+5Xi0fb1"
    "hgrfWv0H7Xta4wuML6n8piytI6/q76f/xNDfTz+19vfTI67sWYcqo2/tvYZI7Ux2T4Xvpw8ZvV51ZTLaLv2VKFrbbemyBIVq/7gwGLwn+7Rj/U"
    "z+6lbx0uGiX5O7EArlo9wzKaWPtzbD3DVnbu9ec+a2wdec6V5o7qqZvpckmsnvBCqj3164vtD+9u/5a87EzQtDRa8dz13yiLLu1aVefbxwdam/"
    "OnhtrXR1qbyJbPVofmhvo3x1qXMxaKdeqHa88DnmK9tXp+heXWrXje/qflyq9+pShXFkJFVeJo3OE7TO68gVo/e/jty5nuG2uFPvjV4vhhvrHD"
    "wWriO3+kbRN3jKFrH6r/Ivuyy335b6yonc2fxtiwPmvy33y/8+Xn2jH651pj5SPMFvdl6YPX1Xfnp654wNdcPR44evzTV/zcn2k/7O2e7zfHLQ"
    "/Kdf1/nxL1/fb81Y60x9Z/E1v+4XZdODR3Prwh2fVnlTdC6f+1B+a7zqeOVVoIvDe0TttanyKtDnYtBOvXd431/6+13d6w11rwL9tZflZje8Z4"
    "etFzlAHDp06IWPVlzv/dALh73e+y1PX9Lrvd946JYffeLRx1y9HQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    "AAAAAP7f8CMpTXsW/n9S9xSIvqZjKedvPYG2dET/+1BL6blLO4PoiM7zNfrdtbYf8QTa0hEd0REd0blcotdu+s3Hn374jvHeSU8+/flbuhNu/J"
    "Uvnn34nvHCnFf90re+84mXDbOIW3/nySc++arBC2WgYykd6Z3SeZftrpQm2hNTuhARcTSl/9me9E/KL33Vf771Gv6FbpP6L7cmfbzR+n3kXdlN"
    "One9P6UjcfWplFJaOlC4w5Hu+wLPZlPuTSml1Hxf9ULLM7DR6NektJTVi+Mp/bfCnb2h/YSvtKvXj7YnPdjaoGfavz83nos+kk1+rrFG9M79NS"
    "crFyr65kevn0lpqjVlLOX+3J2UeSab9M+7kyYiIt7T/f2zueivaE/8yBrR93V+b68fvQu9LKNf4n16cyriQ60fXx5xbq73r7eVbj/6h/3v63B3"
    "JzzyX9s/3TN4+SMPdX7c+oF+C3Ugt8m+FHHFeERE/SMRv1tY9nTE8h27tu9+zWx70r5GxPI9u3a86O2dWy3/2xt27bjpRMTIVGfankZ84obtN8"
    "1GXDExcPH7xiP+6uCuHT+zGPHOfgtlc4f3qM2k9JmIiBektDJeGt1XW0diI3e2hvf6mc7B2c1nWsP7V1p3OXK8swvYn1JKn4uIuDp1dh7dQ/P8"
    "4WJtJqVz4xERe9r7i9JCL8O3Vi919HhlSueyP/5d4a6uTOkv2hv9myNbMzp76RdPRETc0T5S25nSUjd6toO+K6XvD4q+NaXV1kOqHc1WvtJCRR"
    "8qeuHTUoOjj6aUDkSMLKQ0Wbirf1baTveXj8c7MY+3731/yvpFXNM9AqyMvr9b+Mezm5YW6kMUm2/lvoiPRuxpxNLJwp8aEYUjuyMR31isvp90"
    "IqKze0hHW//+cI3/wIGIX85+fGoxxqoX6kBu830q4vpG/GLE/6nI2TupfiTi3n73842IzksxF+azk4OIkUH/ualYbq9pzenYMl61UNEvgacWY8"
    "vk2FTEuyv+2DuWj0Qs990MVyLemPu5VXIuRgf95xqx3Ck81xkpGqJfaqtHIj7+8ojzJys2897d/GjkIpXG94ht7Z//plty0H9gNKIZheilhYo+"
    "lLvX92mpL0Vc8d6IT5X+8N2If9mz1V2dj1R1MNf+YSa33gzYbscivtf55Wwremmhol8KS7NRn4zmsaoB+4qP5wNsy23DXbt/7gtPppSWc9EXh4"
    "u+K6I7vDRb0UsLFf1SSMciIs7Pl6MvRrz927f07OFnSlv34e9+/mevLUycH27JjYh3/E3LQno2i15cqOiXxFcjIt5Vnt48EhE7H/v2mxvdSKVd"
    "+useuvgFNyK2ZRrtI7jSQkW/NKfqJyKWZyv+8EeLERHXP/K1l/U5h4v4R3+4iQ+k0Wehom++kcmIVLk2ZO94/dTXX9Uv+r/f/FWwvFDRN9/ORs"
    "SWA1V/+drLW5HHvjReeeIeo1MRzQ8f2rWtVhvbrIdTXqjom++dERGfq/zTn+/+14sREVs+Wx19T0Tz0K89dmbxYpfd/TZOrVYb77NQ0TdFLb+1"
    "3hfRfle95Owndx9ejIifrj4B2xXxlT/dyAMZX3Ohol+K6HsinpvLfwSiUODzLzoRMXagFf2NvX880H0xvrb+R7HYJ3rPQkW/BNFr90d8Yar9wZ"
    "UqT98z33ptdCFie++fJmN1rn04uP5HcSbiTWsuVPQNyY3Ouehjk9E8+tWBH2xanWpt4n9dfDy18Vhp785H1/+A/nrQ/6+9UNE35Uy4d7N8bcT5"
    "+eUTUfto/9n+pPVmykrEWKMwYHRejL9h/cPMSsTYmgu9uD2H6OVd6PXdBUxH/HrEb0Xc3H/OZuuJX40Ym+hXcMihOOUO9FcjtkystdC0aEvfgD"
    "MRd2c/dl/32DkeyyciTkdsnRy0baaIaJ6IuL+nYHfM6HsgWHSyuyNoTke8d62F5mcQfd2ejtidFZruTHxLxFOLrXfVP9Z3zqsiFiIiTkTcnB/f"
    "01xn098z/HhT72zdsxFvbay10PwMoq/XcsQLWuP7vu5J+nTEnRERf9x6ZS7vLZ3zqTdlb699vfudhNanYWfbg0f9gzH0lt79WNWfR2ztDB31n6"
    "1eaH4GKg34CHR9IaX/HhFx9UJqfxr2pe3PmtbPpHRf74x3Xcje4fyx1idmI+qnCp9735/ShfGIqL2++92n/blHcDSl4pn4/pQu3JKtXrWZ7tfk"
    "rrr3fPVC8zOw3ujxnpTS+6/dftOpdC6LXjve+bjy7aWPK9+V0u8d3LVtx2vOpHSh9ay/MqW09IvXbt99uPWB5ytSSqf3brvucErnh4x+Zf6raS"
    "9NKa28f++2XTf+0kI6X73QK32BcSPRf6LzifiPZNHHUmpmO8wt3R+70TuyLzSPLvR+gXGk+/sdQ0YfzTccOZVbxvnqhY76AuNG/OV89sNS9rn0"
    "2Bdxfi7b45+IWt9D6dU7szPrNxSmd/Kenx3yQazk18nVwwNumS105YhTtg1op4v/sNg9Sf+P7SPx3454S785P5ytGfHVzn7/obmIiD/K1qPm8F"
    "82fTC/enz7Hd3jzNf1WeiDs8FFD+9Rf3dKKaWPtb/W9OP5by2Oto+c2na8LRu8m7lD8+zKEZ0rUVy/kF1IYnTI4T1i5K2PLHRG6/rhbPT+vYm+"
    "C+2ZgXUPHK955Ozvv3nom++49TcfP/uNB3o+wlK79Xee/M4nu59c3P2r33rikxv5IOONv/L42S88cMvAhQIAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAl53apbvrP/Hsbsiz"
    "k5fqnuue3MuP6KIjOqIjOqIjOqIjOqIjOqIjOqIjOqIjOqKLjuiIjuiIjuiIjuiIjuiIjuiIjuiIjuiILjqiIzqiIzqiIzqiIzqiIzqiIzqiIz"
    "qiI7roiI7oiI7oiI7oiI7oiI7oiI7oiI7oiI7ooiM6oiM6oiM6oiM6oiM6oiM6oiM6oiM6oiO66IiO6IiO6IiO6IiO6IiO6IiO6IiO6IiO6KIj"
    "OqIjOqIjOqIjOqIjOqIjOqIjOqIjOqKLjuiIjuiIjuiIjuiIjuiIjuiIjuiIjuiILjqiIzqiIzqiIzqiIzqiIzqiIzqiIzqiI7roiI7oiI7oiI"
    "7oiI7oiI7oiI7oiI7oiI7oiC46oiM6oiM6oiM6oiM6oiM6oiM6oiM6oiO66IiO6IiO6IiO6IiO6IiO6IiO6IiO6IiO6KIjOqIjOqIjOqIjOqIj"
    "OqIjOqIjOqIjOqKLjuiIjuiIjuiIjuiIjuiIjuiIjuiIjuiILjqiIzqiIzqiIzqiIzqiIzqiIzqiIzqiIzqii47oiI7oiI7oiI7oiI7oiI7oiI"
    "7oiI7oiC46oiM6oiM6oiM6oiM6oiM6oiM6oiM6oiO66IiO6IiO6IiO6IiO6IiO6IiO6IiO6IiO6KIjOqIjOqIjOqIjOqIjOqIjOqIjOqIjOqKL"
    "juiIjuiIjuiIjuiIjuiIjuiIjuiIjuiIjuiiIzqiIzqiIzqiIzqiIzqiIzqiIzqiIzqii47oiI7oiI7oiI7oiI7oiI7oiI7oiI7oiC46oiM6oi"
    "M6oiM6oiM6oiM6oiM6oiM6oiO66IiO6IiO6IiO6IiO6IiO6IiO6IiO6IiO6KIjOqIjOqIjOqIjOqIjOqIjOqIjOqIjOqIjuuiIjuiIjuiIjuiI"
    "juiIjuiIjuiIjuiIjuiiIzqiIzqiIzqiIzqiIzqiIzqiIzqiIzqii47oiI7oiI7oiI7oiI7oiI7oiI7oiI7oiC46oiM6oiM6oiM6oiM6oiM6oi"
    "M6oiM6oiM6AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAPB88n8B4DGHmIJ4mS8AAAAASUVORK5CYII="
)

def verify_pro_scanner(tap, tap_tab, find, shell, adb, shot, back, open_picker):
    """Prove bilingual searchable PDF, page order, A4, and restoration of original colors."""
    pkg = "com.flux.docs.preview"
    def index():
        return json.loads(shell("run-as",pkg,"cat","files/documents/index.json"))
    before = {item["id"] for item in index()}
    with tempfile.TemporaryDirectory() as d:
        directory=pathlib.Path(d)
        for name,encoded in [("FluxArabicScan.png",MIXED_PNG),("FluxColorScan.png",COLOR_PNG)]:
            path=directory/name
            path.write_bytes(base64.b64decode(encoded))
            adb("push",str(path),"/sdcard/Download/"+name)
        tap_tab("Scan")
        tap("Import photos")
        open_picker("FluxArabicScan.png",True)
        find("Scan preview",45)
        find("Scan page 1")
        tap("Photos")
        open_picker("FluxColorScan.png",True)
        find("8 more pages can be added",45)
        tap("Next scan page")
        find("Scan page 2")
        tap("B&W")
        time.sleep(1)
        tap("Move page earlier")
        find("Scan page 1")
        tap("Original")
        time.sleep(1)
        shot("scan-multipage")
        tap("Save PDF")
        find("Searchable PDF")
        shot("scan-export")
        tap("Save")
        find("PDF page 1",90)
        entry=next(item for item in index() if item["id"] not in before and item["type"]=="pdf" and not item.get("externalPath"))
        pdf=directory/"result.pdf"
        pdf.write_bytes(adb("exec-out","run-as",pkg,"cat","files/documents/"+entry["id"]+".pdf"))
        info=subprocess.check_output(["pdfinfo","-f","1","-l","2",str(pdf)],text=True)
        assert re.search(r"^Pages:\s+2$",info,re.M),info
        sizes=re.findall(r"Page\s+\d+ size:\s*([\d.]+) x ([\d.]+)",info)
        assert [(round(float(w)),round(float(h))) for w,h in sizes]==[(595,842),(842,595)],info
        first=subprocess.check_output(["pdftotext","-f","1","-l","1",str(pdf),"-"],text=True)
        second=subprocess.check_output(["pdftotext","-f","2","-l","2",str(pdf),"-"],text=True)
        def normalize(value):
            return " ".join("".join(ch for ch in value if unicodedata.category(ch)!="Cf").split())
        assert "COLOR PAGE 2" in normalize(first),first
        assert "Invoice number 12345" in normalize(second),second
        assert "هذا اختبار للوثائق العربية" in normalize(second),second
        # Independently render the first page: its red patch must survive B&W -> reorder -> Original.
        prefix=directory/"render"
        subprocess.check_call(["pdftoppm","-f","1","-l","1","-scale-to","160","-singlefile",str(pdf),str(prefix)])
        ppm=prefix.with_suffix(".ppm").read_bytes()
        header=re.match(rb"P6\s+(\d+)\s+(\d+)\s+255\s",ppm)
        assert header,ppm[:100]
        pixels=ppm[header.end():]
        red=sum(1 for i in range(0,len(pixels)-2,3) if pixels[i]>170 and pixels[i+1]<70 and pixels[i+2]<95)
        assert red>500,red
        shot("searchable-scan")
        back()
    print("Pro scanner: mixed Arabic/English extracted from exported PDF, exact A4, retained order and restored color verified.")
